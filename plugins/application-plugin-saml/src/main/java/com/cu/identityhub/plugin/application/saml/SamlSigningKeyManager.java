package com.cu.identityhub.plugin.application.saml;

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
import java.io.ByteArrayInputStream;
import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Security;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * SAML IdP 签名密钥集：首次启动生成 RSA 2048 自签证书并写入宿主状态，后续启动与所有实例复用。
 *
 * <p>同一时间只有 ACTIVE 密钥用于断言签名；NEXT/ACTIVE/RETIRED 证书同时发布到 metadata。
 * 密钥集更新使用 CAS 重试，保证多实例并发轮转不丢更新；私钥不出现在响应、日志或 metadata 中。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SamlSigningKeyManager implements ApplicationPluginSigningKeyManager {

    /** 密钥材料诊断日志；只记录异常类型，不记录私钥或证书内容。 */
    private static final Logger log = LoggerFactory.getLogger(SamlSigningKeyManager.class);

    /** 插件标识。 */
    private static final String PLUGIN_ID = SamlApplicationPlugin.PLUGIN_ID;

    /** 当前只实现全局作用域；多租户后续使用 tenant:&lt;id&gt;。 */
    private static final String STATE_SCOPE = "global";

    /** SAML IdP 签名密钥集的状态键。 */
    private static final String STATE_KEY = "saml-idp-signing";

    /** 签名算法。 */
    private static final String ALGORITHM = "SHA256withRSA";

    /** metadata 发布路径。 */
    private static final String PUBLICATION_PATH = "/application/saml/metadata";

    /** 管理面插件签名密钥描述。 */
    private static final SigningKeyPluginDescriptor PLUGIN_DESCRIPTOR = new SigningKeyPluginDescriptor(
            PLUGIN_ID, STATE_SCOPE, "SAML IdP 断言签名", ALGORITHM, PUBLICATION_PATH);

    /** 宿主插件状态服务。 */
    private final ApplicationPluginStateService stateService;

    /** JSON 处理器。 */
    private final ObjectMapper objectMapper;

    /** key set 编解码器。 */
    private final SigningKeySetCodec codec;

    /**
     * 构造 SAML 签名密钥管理器并初始化密钥集。
     *
     * @param stateService 宿主插件状态服务
     * @param objectMapper JSON 处理器
     */
    public SamlSigningKeyManager(ApplicationPluginStateService stateService, ObjectMapper objectMapper) {
        this.stateService = stateService;
        this.objectMapper = objectMapper;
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
        // 插件契约层复验原因：紧急停用不可逆，原因须在任何调用路径上都留痕，不能只信管理端先行校验。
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
     * 返回当前 ACTIVE 签名密钥。
     *
     * @return 当前签名密钥
     */
    public SamlIdpKey key() {
        // 断言签名只读取 ACTIVE：NEXT/RETIRED 仅用于验证方验签，不能参与新签名。
        return parseBundle(loadKeySet().requireActiveKey().material().privateMaterial());
    }

    /**
     * 返回当前 ACTIVE 签名证书的 Base64 DER。
     *
     * @return 证书 Base64 DER
     */
    public String certificateBase64() {
        return key().certificateBase64();
    }

    /**
     * 返回所有应发布证书对应的密钥，ACTIVE 优先，其次 NEXT，最后 RETIRED。
     *
     * @return 可发布密钥列表
     */
    public List<SamlIdpKey> publishedIdpKeys() {
        // 只发布 ACTIVE/NEXT/RETIRED；DISABLED/DESTROYED 证书必须从 metadata 消失。
        return loadKeySet().publishedKeys().stream()
                .map(key -> parseBundle(key.material().privateMaterial()))
                .toList();
    }

    private void initialize() {
        // 1. 先读状态；已有 key set 时只解析，不重新生成，避免重启意外轮换。
        Optional<String> existing = stateService.get(PLUGIN_ID, STATE_SCOPE, STATE_KEY);
        if (existing.isPresent()) {
            load(existing.get());
            return;
        }
        // 2. 首次启动生成单 ACTIVE 密钥和自签证书，metadata 立即可发布。
        SigningKeyEntry active = generateEntry(SigningKeyStatus.ACTIVE);
        SigningKeySet generated = new SigningKeySet(SigningKeySet.CURRENT_VERSION, List.of(active));
        // 3. 首次启动用 putIfAbsent 竞争唯一写入权：失败方不能覆盖获胜方，否则多实例会发布不同证书。
        if (stateService.putIfAbsent(PLUGIN_ID, STATE_SCOPE, STATE_KEY, codec.serialize(generated))) {
            return;
        }
        // 4. 并发启动时另一个节点可能先写入；必须以已持久化的密钥集为准，避免证书分叉。
        load(requireState());
    }

    private SigningKeySet loadKeySet() {
        return load(requireState());
    }

    private SigningKeySet load(String raw) {
        // 本工程未发布，只支持新 key set 信封；旧 {privateKey, certificate} 格式不做迁移。
        // 读到旧格式直接 fail-closed，开发库需删除旧 plugin_state 行或重建数据库。
        if (!codec.isEnvelope(raw)) {
            throw new SigningKeyException(SigningKeyError.INVALID_STATE,
                    "SAML IdP signing key state uses an unsupported format");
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
            // 1. 固定 RSA 2048 + SHA256withRSA，覆盖标准 SAML SP 的验签能力。
            // 2. 自签证书沿用现有 10 年有效期，避免本地/演示环境频繁到期；轮转由管理员显式触发。
            Security.addProvider(new BouncyCastleProvider());
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair keyPair = generator.generateKeyPair();

            X500Name subject = new X500Name("CN=identity-hub-saml,O=Identity Hub,C=CN");
            // 生效时间回拨一分钟：容忍验签方与签发方的小幅时钟漂移，避免证书刚生成即因「尚未生效」被拒。
            Date notBefore = Date.from(Instant.now().minus(1, ChronoUnit.MINUTES));
            Date notAfter = Date.from(Instant.now().plus(3650, ChronoUnit.DAYS));
            X509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                    subject,
                    BigInteger.valueOf(System.currentTimeMillis()),
                    notBefore,
                    notAfter,
                    subject,
                    keyPair.getPublic());
            ContentSigner signer = new JcaContentSignerBuilder("SHA256withRSA").build(keyPair.getPrivate());
            X509Certificate certificate = new JcaX509CertificateConverter()
                    .getCertificate(builder.build(signer));

            String privateKeyBase64 = Base64.getEncoder().encodeToString(keyPair.getPrivate().getEncoded());
            String certificateBase64 = Base64.getEncoder().encodeToString(certificate.getEncoded());
            String privateMaterial = bundle(privateKeyBase64, certificateBase64);
            String at = Instant.now().toString();
            String activatedAt = status == SigningKeyStatus.ACTIVE ? at : null;
            // 3. keyId 使用证书 SHA-256 指纹；保留公钥 PEM 供管理面展示和 metadata 发布。
            return new SigningKeyEntry(fingerprint(certificate), status, at, activatedAt, null, null, null,
                    certificate.getNotAfter().toInstant().toString(),
                    new SigningKeyMaterial(privateMaterial, pem(certificate), "PEM"));
        } catch (Exception e) {
            throw new IllegalStateException("Unable to generate SAML IdP signing key", e);
        }
    }

    private String bundle(String privateKeyBase64, String certificateBase64) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("privateKey", privateKeyBase64);
        root.put("certificate", certificateBase64);
        try {
            return objectMapper.writeValueAsString(root);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to persist SAML IdP signing key", e);
        }
    }

    private SamlIdpKey parseBundle(String material) {
        try {
            // 1. 从插件私有 bundle 中读取 Base64 私钥和证书，宿主不解释这两个字段。
            JsonNode root = objectMapper.readTree(material);
            if (root == null || !root.isObject()) {
                throw new SigningKeyException(SigningKeyError.INVALID_STATE,
                        "invalid SAML IdP signing key material");
            }
            String privateKeyBase64 = requiredText(root, "privateKey");
            String certificateBase64 = requiredText(root, "certificate");
            byte[] privateKeyBytes = Base64.getDecoder().decode(privateKeyBase64);
            PrivateKey privateKey = KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(privateKeyBytes));
            byte[] certificateBytes = Base64.getDecoder().decode(certificateBase64);
            X509Certificate certificate = (X509Certificate) CertificateFactory.getInstance("X.509")
                    .generateCertificate(new ByteArrayInputStream(certificateBytes));
            // 2. 返回签名密钥对象；certificateBase64 保留给 metadata 和 KeyInfo 使用。
            return new SamlIdpKey(privateKey, certificate, certificateBase64);
        } catch (SigningKeyException e) {
            throw e;
        } catch (Exception e) {
            // 解析失败只记录异常类型，不把 bundle 内容带进消息或日志。
            log.warn("SAML IdP signing key material is invalid: exception={}",
                    e.getClass().getSimpleName());
            throw new SigningKeyException(SigningKeyError.INVALID_STATE,
                    "invalid SAML IdP signing key material");
        }
    }

    private String requiredText(JsonNode root, String field) {
        JsonNode value = root.get(field);
        if (value == null || !value.isString() || value.asString().isBlank()) {
            throw new SigningKeyException(SigningKeyError.INVALID_STATE,
                    "invalid SAML IdP signing key material");
        }
        return value.asString();
    }

    private String fingerprint(X509Certificate certificate) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded());
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            log.error("SAML IdP certificate fingerprint failed: exception={}",
                    e.getClass().getSimpleName());
            throw new SigningKeyException(SigningKeyError.INVALID_STATE,
                    "invalid SAML IdP certificate");
        }
    }

    private String pem(X509Certificate certificate) {
        try {
            String base64 = Base64.getMimeEncoder(64, new byte[]{'\n'})
                    .encodeToString(certificate.getEncoded());
            return "-----BEGIN CERTIFICATE-----\n" + base64 + "\n-----END CERTIFICATE-----";
        } catch (Exception e) {
            log.error("SAML IdP certificate PEM encoding failed: exception={}",
                    e.getClass().getSimpleName());
            throw new SigningKeyException(SigningKeyError.INVALID_STATE,
                    "invalid SAML IdP certificate");
        }
    }

    private String requireState() {
        // 运行时状态缺失视为损坏：不能静默生成新证书，否则 SP 会突然看到一张陌生证书。
        return stateService.get(PLUGIN_ID, STATE_SCOPE, STATE_KEY)
                .orElseThrow(() -> new SigningKeyException(SigningKeyError.INVALID_STATE,
                        "SAML IdP signing key state is missing"));
    }

    private SigningKeyDescriptor descriptor(SigningKeySet keySet, String keyId) {
        return keySet.findKey(keyId)
                .map(key -> SigningKeyDescriptor.from(PLUGIN_DESCRIPTOR, key))
                .orElseThrow(() -> new SigningKeyException(SigningKeyError.NOT_FOUND,
                        "signing key not found: " + keyId));
    }

    /**
     * 当前 IdP 签名密钥与证书。
     *
     * @param privateKey 私钥
     * @param certificate X.509 证书
     * @param certificateBase64 证书的 Base64 DER
     * @author kewen
     * @since 2026-12-07
     */
    public record SamlIdpKey(PrivateKey privateKey, X509Certificate certificate, String certificateBase64) {
    }
}
