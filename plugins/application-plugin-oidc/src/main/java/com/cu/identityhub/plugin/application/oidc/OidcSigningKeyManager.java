package com.cu.identityhub.plugin.application.oidc;

import com.cu.identityhub.plugin.application.core.host.ApplicationPluginStateService;
import com.cu.identityhub.plugin.application.core.signing.ApplicationPluginSigningKeyManager;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyDescriptor;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyEntry;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyError;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyException;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyMaterial;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyPluginDescriptor;
import com.cu.identityhub.plugin.application.core.signing.SigningKeySet;
import com.cu.identityhub.plugin.application.core.signing.SigningKeySetCodec;
import com.cu.identityhub.plugin.application.core.signing.SigningKeySetTransitions;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyStatus;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.text.ParseException;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import tools.jackson.databind.ObjectMapper;

/**
 * OIDC 应用插件的 RSA 签名密钥集：通过宿主状态服务持久化多把密钥，
 * 同一时间只有 ACTIVE 密钥用于签发，NEXT/ACTIVE/RETIRED 公钥同时发布到 JWKS。
 *
 * <p>密钥集更新使用 CAS 重试，保证多实例并发轮转不丢更新；每次签名和 JWKS 请求都读取最新状态，
 * 避免轮转或紧急轮转在其他实例上延迟生效。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public class OidcSigningKeyManager implements ApplicationPluginSigningKeyManager {

    /** 密钥材料解析失败诊断日志；只记录异常类型，不记录 JWK 内容。 */
    private static final Logger log = LoggerFactory.getLogger(OidcSigningKeyManager.class);

    /** 插件标识。 */
    private static final String PLUGIN_ID = OidcApplicationPlugin.PLUGIN_ID;

    /** 当前只实现全局作用域；多租户后续使用 tenant:&lt;id&gt;。 */
    private static final String STATE_SCOPE = "global";

    /** OIDC id_token 签名密钥集的状态键。 */
    private static final String STATE_KEY = "oidc-id-token-signing";

    /** 签名算法。 */
    private static final String ALGORITHM = "RS256";

    /** JWKS 发布路径。 */
    private static final String PUBLICATION_PATH = "/application/oidc/jwks";

    /** 管理面插件签名密钥描述。 */
    private static final SigningKeyPluginDescriptor PLUGIN_DESCRIPTOR = new SigningKeyPluginDescriptor(
            PLUGIN_ID, STATE_SCOPE, "OIDC id_token 签名", ALGORITHM, PUBLICATION_PATH);

    /** 宿主插件状态服务。 */
    private final ApplicationPluginStateService stateService;

    /** key set 编解码器。 */
    private final SigningKeySetCodec codec;

    /**
     * 构造 OIDC 签名密钥管理器并初始化密钥集。
     *
     * @param stateService 宿主插件状态服务
     * @param objectMapper JSON 处理器
     */
    public OidcSigningKeyManager(ApplicationPluginStateService stateService, ObjectMapper objectMapper) {
        this.stateService = stateService;
        this.codec = new SigningKeySetCodec(objectMapper);
        initialize();
    }

    @Override
    public String pluginId() {
        return PLUGIN_ID;
    }

    @Override
    public SigningKeyPluginDescriptor pluginDescriptor() {
        return PLUGIN_DESCRIPTOR;
    }

    @Override
    public List<SigningKeyDescriptor> listKeys() {
        return loadKeySet().keys().stream()
                .map(key -> SigningKeyDescriptor.from(PLUGIN_DESCRIPTOR, key))
                .toList();
    }

    @Override
    public SigningKeyDescriptor rotate() {
        SigningKeyEntry next = generateEntry(SigningKeyStatus.NEXT);
        SigningKeySet updated = mutate(current -> SigningKeySetTransitions.rotate(current, next));
        return descriptor(updated, next.keyId());
    }

    @Override
    public SigningKeyDescriptor activate(String keyId) {
        SigningKeySet updated = mutate(current ->
                SigningKeySetTransitions.activate(current, keyId, Instant.now()).keySet());
        return descriptor(updated, keyId);
    }

    @Override
    public SigningKeyDescriptor disable(String keyId) {
        SigningKeySet updated = mutate(current ->
                SigningKeySetTransitions.disable(current, keyId, Instant.now(), "MANUAL"));
        return descriptor(updated, keyId);
    }

    @Override
    public SigningKeyDescriptor destroy(String keyId) {
        SigningKeySet updated = mutate(current ->
                SigningKeySetTransitions.destroy(current, keyId, Instant.now()));
        return descriptor(updated, keyId);
    }

    @Override
    public SigningKeyDescriptor emergencyRotate(String reason) {
        // 插件契约层复验原因：不能只依赖管理端先行校验，任何调用方都必须为不可逆的紧急停用留痕。
        if (reason == null || reason.isBlank()) {
            throw new SigningKeyException(SigningKeyError.OPERATION_NOT_ALLOWED,
                    "emergency rotation reason is required");
        }
        SigningKeyEntry generated = null;
        // 重试时重新判断当前是否已有 NEXT：如果其他实例刚预发布了一把，就直接复用它，避免浪费密钥。
        for (int attempt = 0; attempt < 3; attempt++) {
            String raw = requireState();
            SigningKeySet current = load(raw);
            SigningKeyEntry candidate = current.nextKey().orElse(null);
            if (candidate == null) {
                if (generated == null) {
                    generated = generateEntry(SigningKeyStatus.NEXT);
                }
                candidate = generated;
            }
            SigningKeySetTransitions.EmergencyRotateResult result =
                    SigningKeySetTransitions.emergencyRotate(current, candidate, Instant.now(), reason);
            if (stateService.compareAndSet(PLUGIN_ID, STATE_SCOPE, STATE_KEY, raw,
                    codec.serialize(result.keySet()))) {
                return SigningKeyDescriptor.from(PLUGIN_DESCRIPTOR, result.activated());
            }
        }
        throw new SigningKeyException(SigningKeyError.STATE_CONFLICT,
                "concurrent signing key update; retry");
    }

    /**
     * 发布当前所有可验签公钥的 JWKS JSON。
     *
     * @return JWKS 对象
     */
    public Map<String, Object> publicJwks() {
        // 只发布 ACTIVE/NEXT/RETIRED；DISABLED/DESTROYED 必须从验证方信任集中消失。
        List<JWK> publicKeys = loadKeySet().publishedKeys().stream()
                .map(key -> (JWK) parseKey(key.material().privateMaterial()).toPublicJWK())
                .toList();
        return new JWKSet(publicKeys).toJSONObject();
    }

    /**
     * 返回当前 ACTIVE 签名公钥，供测试验签。
     *
     * @return 当前 ACTIVE 公钥
     */
    public RSAKey publicKey() {
        return parseKey(loadKeySet().requireActiveKey().material().privateMaterial()).toPublicJWK();
    }

    /**
     * 验签已签发的 id_token 并返回声明集，供登出 hint 识别使用。
     * 只验签名，<b>不校验过期时间</b>：登出标准允许过期 hint 在原会话仍在时接受，
     * 过期与否由调用方结合会话归属自行决策。验签失败、密钥已停用销毁或格式非法时返回空。
     *
     * @param idToken 签名后的 id_token 原文（不得记录到日志）
     * @return 验签通过时的声明集；验签失败时返回空
     */
    public Optional<JWTClaimsSet> verifyIdToken(String idToken) {
        // 1. 解析 JWT 并限定 RS256 与 kid：算法或标识不可信的 token 不进入验签环节。
        SignedJWT jwt;
        try {
            jwt = SignedJWT.parse(idToken);
        } catch (ParseException e) {
            // 解析失败只记录异常类型，不记录 token 原文。
            log.warn("OIDC id_token parse failed for verification: exception={}", e.getClass().getSimpleName());
            return Optional.empty();
        }
        String keyId = jwt.getHeader().getKeyID();
        if (keyId == null || !JWSAlgorithm.RS256.equals(jwt.getHeader().getAlgorithm())) {
            return Optional.empty();
        }

        // 2. 在已发布公钥集（ACTIVE/NEXT/RETIRED）中按 kid 找验签密钥：
        //    DISABLED/DESTROYED 密钥已退出信任集，其签发的 token 不再被接受（含轮转后旧 hint）。
        SigningKeySet keySet = loadKeySet();
        Optional<SigningKeyEntry> entry = keySet.publishedKeys().stream()
                .filter(key -> keyId.equals(key.keyId()))
                .findFirst();
        if (entry.isEmpty()) {
            return Optional.empty();
        }

        // 3. 验签；声明的任何字段在验签通过前一律不可信。
        try {
            RSAKey publicKey = parseKey(entry.get().material().privateMaterial()).toPublicJWK();
            if (!jwt.verify(new RSASSAVerifier(publicKey.toRSAPublicKey()))) {
                return Optional.empty();
            }
            return Optional.of(jwt.getJWTClaimsSet());
        } catch (JOSEException | ParseException e) {
            log.warn("OIDC id_token verification failed: exception={}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    /**
     * 返回当前 ACTIVE 密钥标识。
     *
     * @return 当前 kid
     */
    public String getKeyId() {
        return loadKeySet().requireActiveKey().keyId();
    }

    /**
     * 签发 RS256 id_token。
     *
     * @param issuer 发行方
     * @param subject 主体
     * @param audience 受众
     * @param nonce OIDC nonce
     * @param ttlSeconds 有效期秒数
     * @param extraClaims 额外声明
     * @return 签名后的 id_token
     * @throws IllegalStateException JWT 签名失败时抛出
     */
    public String signIdToken(String issuer,
                              String subject,
                              String audience,
                              String nonce,
                              long ttlSeconds,
                              Map<String, Object> extraClaims) {
        // 每次签名都重新读取 ACTIVE：多实例轮转后不能继续用进程内旧密钥。
        SigningKeyEntry active = loadKeySet().requireActiveKey();
        RSAKey signingKey = parseKey(active.material().privateMaterial());
        try {
            long now = Instant.now().getEpochSecond();
            JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                    .issuer(issuer)
                    .subject(subject)
                    .audience(audience)
                    .issueTime(Date.from(Instant.ofEpochSecond(now)))
                    .expirationTime(Date.from(Instant.ofEpochSecond(now + ttlSeconds)))
                    .claim("nonce", nonce);
            if (extraClaims != null) {
                extraClaims.forEach((name, value) -> {
                    if (value != null) {
                        claims.claim(name, value);
                    }
                });
            }

            SignedJWT jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256)
                            .keyID(active.keyId())
                            .type(JOSEObjectType.JWT)
                            .build(),
                    claims.build());
            jwt.sign(new RSASSASigner(signingKey));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("Failed to sign OIDC id_token", e);
        }
    }

    private void initialize() {
        // 1. 先读状态；已有 key set 时只解析，不重新生成，避免重启意外轮换。
        Optional<String> existing = stateService.get(PLUGIN_ID, STATE_SCOPE, STATE_KEY);
        if (existing.isPresent()) {
            load(existing.get());
            return;
        }
        // 2. 首次启动生成单 ACTIVE key set，公钥立即可发布。
        SigningKeyEntry active = generateEntry(SigningKeyStatus.ACTIVE);
        SigningKeySet generated = new SigningKeySet(SigningKeySet.CURRENT_VERSION, List.of(active));
        // 3. 首次启动用 putIfAbsent 竞争唯一写入权：失败方不能覆盖获胜方，否则多实例会发布不同 JWKS。
        if (stateService.putIfAbsent(PLUGIN_ID, STATE_SCOPE, STATE_KEY, codec.serialize(generated))) {
            return;
        }
        // 4. 并发启动时另一个节点可能先写入；必须以已持久化的密钥集为准，避免 JWKS 分叉。
        load(requireState());
    }

    private SigningKeySet loadKeySet() {
        return load(requireState());
    }

    private SigningKeySet load(String raw) {
        // 本工程未发布，只支持新 key set 信封；旧单密钥格式不做迁移。
        // 读到旧格式直接 fail-closed，开发库需删除旧 plugin_state 行或重建数据库。
        if (!codec.isEnvelope(raw)) {
            throw new SigningKeyException(SigningKeyError.INVALID_STATE,
                    "OIDC signing key state uses an unsupported format");
        }
        return codec.parse(raw);
    }

    private SigningKeySet mutate(UnaryOperator<SigningKeySet> mutation) {
        // 1. 每次重试都重新读取当前值，不能复用上一次读到的对象。
        // 2. 状态机只做纯内存状态变更，不在这里生成或解析密钥材料。
        // 3. CAS 成功才提交；失败说明其他实例先改了 key set，重读后重试，3 次后返回冲突。
        for (int attempt = 0; attempt < 3; attempt++) {
            String raw = requireState();
            SigningKeySet updated = mutation.apply(load(raw));
            if (stateService.compareAndSet(PLUGIN_ID, STATE_SCOPE, STATE_KEY, raw,
                    codec.serialize(updated))) {
                return updated;
            }
        }
        throw new SigningKeyException(SigningKeyError.STATE_CONFLICT,
                "concurrent signing key update; retry");
    }

    private SigningKeyEntry generateEntry(SigningKeyStatus status) {
        try {
            // 1. 固定 RSA 2048 + RS256，覆盖标准 OIDC 客户端的默认验签能力。
            // 2. kid 使用 RFC 7638 thumbprint：同一把密钥在重启和多实例间保持稳定，客户端可按 kid 选公钥。
            RSAKey generated = new RSAKeyGenerator(2048)
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.RS256)
                    .generate();
            RSAKey key = new RSAKey.Builder(generated)
                    .keyIDFromThumbprint()
                    .build();
            String at = Instant.now().toString();
            String activatedAt = status == SigningKeyStatus.ACTIVE ? at : null;
            // 3. 同时保存私钥 JWK（用于签名）和公钥 JWK（用于管理面展示/发布），两者来自同一把密钥。
            return new SigningKeyEntry(key.getKeyID(), status, at, activatedAt, null, null, null, null,
                    new SigningKeyMaterial(key.toJSONString(),
                            key.toPublicJWK().toJSONString(), "JWK"));
        } catch (JOSEException e) {
            throw new IllegalStateException("Failed to generate OIDC signing key", e);
        }
    }

    private RSAKey parseKey(String material) {
        if (material == null || material.isBlank()) {
            throw new SigningKeyException(SigningKeyError.INVALID_STATE,
                    "OIDC signing key material is missing");
        }
        try {
            return RSAKey.parse(material);
        } catch (ParseException e) {
            // 解析失败只记录异常类型，不把 JWK 内容带进消息或日志。
            log.warn("OIDC signing key material is invalid: exception={}",
                    e.getClass().getSimpleName());
            throw new SigningKeyException(SigningKeyError.INVALID_STATE,
                    "invalid OIDC signing key material");
        }
    }

    private String requireState() {
        // 运行时状态缺失视为损坏：不能静默生成新密钥，否则等于一次意外轮换。
        return stateService.get(PLUGIN_ID, STATE_SCOPE, STATE_KEY)
                .orElseThrow(() -> new SigningKeyException(SigningKeyError.INVALID_STATE,
                        "OIDC signing key state is missing"));
    }

    private SigningKeyDescriptor descriptor(SigningKeySet keySet, String keyId) {
        return keySet.findKey(keyId)
                .map(key -> SigningKeyDescriptor.from(PLUGIN_DESCRIPTOR, key))
                .orElseThrow(() -> new SigningKeyException(SigningKeyError.NOT_FOUND,
                        "signing key not found: " + keyId));
    }
}
