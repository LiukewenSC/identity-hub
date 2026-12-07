package com.cu.sso.application.oidc;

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
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

/**
 * OIDC 应用插件的进程内 RSA 签名密钥：生成 kid、发布公钥 JWKS 并签发 RS256 id_token。
 * 私钥只保留在本服务内，JWKS 只输出公钥参数。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class OidcKeyService {

    /** 当前 RSA 密钥对。 */
    private final RSAKey rsaKey;

    /** 当前密钥标识。 */
    private final String keyId;

    public OidcKeyService() {
        try {
            this.keyId = UUID.randomUUID().toString().replace("-", "");
            this.rsaKey = new RSAKeyGenerator(2048)
                    .keyID(keyId)
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.RS256)
                    .generate();
        } catch (JOSEException e) {
            throw new IllegalStateException("Failed to generate OIDC signing key", e);
        }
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
