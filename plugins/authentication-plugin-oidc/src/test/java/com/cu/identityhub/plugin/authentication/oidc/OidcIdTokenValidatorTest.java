package com.cu.identityhub.plugin.authentication.oidc;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证 ID Token 签名、issuer、audience、过期时间与 nonce 使用实例配置。
 *
 * @author kewen
 * @since 2026-12-05
 */
class OidcIdTokenValidatorTest {

    private RSAKey key;
    private OidcPluginConfig config;
    private final OidcJwksClient jwksClient = mock(OidcJwksClient.class);
    private OidcIdTokenValidator validator;

    @BeforeEach
    void setUp() throws Exception {
        key = new RSAKeyGenerator(2048).keyID("key-1").generate();
        config = config("http://localhost:9010", "client-1");
        validator = new OidcIdTokenValidator(jwksClient);
    }

    @Test
    void acceptsValidIdToken() throws Exception {
        when(jwksClient.getRsaKey(config, "key-1")).thenReturn(key);

        JWTClaimsSet claims = validator.validate(config, token(key, config.getIssuer(),
                config.getClientId(), Instant.now().plusSeconds(300), "nonce-1"), "nonce-1");

        assertThat(claims.getSubject()).isEqualTo("admin");
    }

    @Test
    void rejectsWrongIssuerAudienceExpiryAndNonce() throws Exception {
        when(jwksClient.getRsaKey(config, "key-1")).thenReturn(key);

        assertThatThrownBy(() -> validator.validate(config, token(key, "http://localhost:9011",
                config.getClientId(), Instant.now().plusSeconds(300), "nonce-1"), "nonce-1"))
                .isInstanceOf(AuthenticationException.class);
        assertThatThrownBy(() -> validator.validate(config, token(key, config.getIssuer(),
                "other-client", Instant.now().plusSeconds(300), "nonce-1"), "nonce-1"))
                .isInstanceOf(AuthenticationException.class);
        assertThatThrownBy(() -> validator.validate(config, token(key, config.getIssuer(),
                config.getClientId(), Instant.now().minusSeconds(10), "nonce-1"), "nonce-1"))
                .isInstanceOf(AuthenticationException.class);
        assertThatThrownBy(() -> validator.validate(config, token(key, config.getIssuer(),
                config.getClientId(), Instant.now().plusSeconds(300), "nonce-2"), "nonce-1"))
                .isInstanceOf(AuthenticationException.class);
    }

    @Test
    void rejectsInvalidSignature() throws Exception {
        RSAKey otherKey = new RSAKeyGenerator(2048).keyID("key-1").generate();
        when(jwksClient.getRsaKey(config, "key-1")).thenReturn(key);

        assertThatThrownBy(() -> validator.validate(config, token(otherKey, config.getIssuer(),
                config.getClientId(), Instant.now().plusSeconds(300), "nonce-1"), "nonce-1"))
                .isInstanceOf(AuthenticationException.class);
    }

    private static OidcPluginConfig config(String issuer, String clientId) {
        return OidcPluginConfig.fromJson("""
                {
                  "issuer":"%s",
                  "clientId":"%s",
                  "clientSecret":"secret-1",
                  "redirectUri":"http://localhost:9001/callback"
                }
                """.formatted(issuer, clientId));
    }

    private String token(RSAKey signingKey, String issuer, String audience,
                         Instant expiresAt, String nonce) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .audience(List.of(audience))
                .subject("admin")
                .expirationTime(Date.from(expiresAt))
                .issueTime(Date.from(Instant.now().minusSeconds(30)))
                .claim("nonce", nonce)
                .build();
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(signingKey.getKeyID()).build(), claims);
        jwt.sign(new RSASSASigner(signingKey));
        return jwt.serialize();
    }
}
