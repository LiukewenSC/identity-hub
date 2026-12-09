package com.cu.sso.application.oidc;

import com.cu.sso.application.core.host.ApplicationPluginStateStore;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.text.ParseException;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.Optional;

/**
 * OIDC 应用插件的 RSA 签名密钥：通过宿主状态存储持久化，生成 RFC 7638 thumbprint 作为
 * {@code kid}，发布公钥 JWKS 并签发 RS256 id_token。
 *
 * <p>私钥只以宿主不透明状态值保存；多实例首次启动通过 {@code putIfAbsent} 竞争，
 * 未写入成功的实例读取获胜值，避免不同节点发布不同 JWKS。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public class OidcKeyService {

    /** 插件标识。 */
    private static final String PLUGIN_ID = OidcApplicationPlugin.PLUGIN_ID;

    /** 当前只实现全局作用域；多租户后续使用 tenant:&lt;id&gt;。 */
    private static final String STATE_SCOPE = "global";

    /** OIDC id_token 签名密钥的状态键。 */
    private static final String STATE_KEY = "oidc-id-token-signing";

    /** 宿主插件状态存储。 */
    private final ApplicationPluginStateStore stateStore;

    /** 当前 RSA 密钥对。 */
    private final RSAKey rsaKey;

    /** 当前密钥标识，等于 RFC 7638 thumbprint。 */
    private final String keyId;

    public OidcKeyService(ApplicationPluginStateStore stateStore) {
        this.stateStore = stateStore;
        this.rsaKey = initialize();
        this.keyId = rsaKey.getKeyID();
    }

    /** 发布当前签名公钥的 JWKS JSON。 */
    public Map<String, Object> publicJwks() {
        return new JWKSet(rsaKey.toPublicJWK()).toJSONObject();
    }

    /** 当前签名公钥，供测试验签。 */
    public RSAKey publicKey() {
        return rsaKey.toPublicJWK();
    }

    public String getKeyId() {
        return keyId;
    }

    /** 初始化并加载或生成密钥。 */
    private synchronized RSAKey initialize() {
        Optional<RSAKey> existing = find();
        if (existing.isPresent()) {
            return existing.get();
        }
        RSAKey generated = generate();
        if (stateStore.putIfAbsent(PLUGIN_ID, STATE_SCOPE, STATE_KEY, generated.toJSONString())) {
            return generated;
        }
        // 并发启动时另一个节点可能先写入；必须以已持久化的密钥为准，避免 JWKS 分叉。
        return find().orElseThrow(() -> new IllegalStateException("Unable to load OIDC signing key"));
    }

    /** 从宿主状态存储读取密钥。 */
    private Optional<RSAKey> find() {
        return stateStore.get(PLUGIN_ID, STATE_SCOPE, STATE_KEY).map(this::parse);
    }

    /** 生成 RSA 2048 密钥，并使用 RFC 7638 thumbprint 作为稳定 kid。 */
    private RSAKey generate() {
        try {
            RSAKey generated = new RSAKeyGenerator(2048)
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.RS256)
                    .generate();
            return new RSAKey.Builder(generated)
                    .keyIDFromThumbprint()
                    .build();
        } catch (JOSEException e) {
            throw new IllegalStateException("Failed to generate OIDC signing key", e);
        }
    }

    /** 把状态存储中的 JWK JSON 还原为签名密钥；失败不输出密钥内容。 */
    private RSAKey parse(String json) {
        try {
            return RSAKey.parse(json);
        } catch (ParseException e) {
            throw new IllegalStateException("Unable to load OIDC signing key", e);
        }
    }

    /**
     * 签发 RS256 id_token。
     *
     * @throws IllegalStateException JWT 签名失败时抛出
     */
    public String signIdToken(String issuer,
                              String subject,
                              String audience,
                              String nonce,
                              long ttlSeconds,
                              Map<String, Object> extraClaims) {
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
                            .keyID(keyId)
                            .type(JOSEObjectType.JWT)
                            .build(),
                    claims.build());
            jwt.sign(new RSASSASigner(rsaKey));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("Failed to sign OIDC id_token", e);
        }
    }
}
