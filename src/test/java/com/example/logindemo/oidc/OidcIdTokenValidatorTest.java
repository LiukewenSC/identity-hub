package com.example.logindemo.oidc;

import com.example.logindemo.config.AppProperties;
import com.example.logindemo.exception.BusinessException;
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
 * 验证 ID Token 签名、issuer、audience、过期时间与 nonce。
 *
 * @author kewen
 * @since 2026-12-05
 */
class OidcIdTokenValidatorTest {

    private RSAKey key;
    private final AppProperties.Oidc properties = new AppProperties.Oidc();
    private final OidcJwksClient jwksClient = mock(OidcJwksClient.class);
    private OidcIdTokenValidator validator;

    @BeforeEach
    void setUp() throws Exception {
        key = new RSAKeyGenerator(2048).keyID("key-1").generate();
        validator = new OidcIdTokenValidator(properties, jwksClient);
    }

    @Test
    void acceptsValidIdToken() throws Exception {
        properties.setIssuer("http://localhost:9010");
        properties.setClientId("client-1");
        when(jwksClient.getRsaKey("key-1")).thenReturn(key);

        JWTClaimsSet claims = validator.validate(token(key, properties.getIssuer(),
                properties.getClientId(), Instant.now().plusSeconds(300), "nonce-1"), "nonce-1");

        assertThat(claims.getSubject()).isEqualTo("admin");
    }

    @Test
    void rejectsWrongIssuerAudienceExpiryAndNonce() throws Exception {
        properties.setIssuer("http://localhost:9010");
        properties.setClientId("client-1");
        when(jwksClient.getRsaKey("key-1")).thenReturn(key);

        assertThatThrownBy(() -> validator.validate(token(key, "http://localhost:9011",
                properties.getClientId(), Instant.now().plusSeconds(300), "nonce-1"), "nonce-1"))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> validator.validate(token(key, properties.getIssuer(),
                "other-client", Instant.now().plusSeconds(300), "nonce-1"), "nonce-1"))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> validator.validate(token(key, properties.getIssuer(),
                properties.getClientId(), Instant.now().minusSeconds(10), "nonce-1"), "nonce-1"))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> validator.validate(token(key, properties.getIssuer(),
                properties.getClientId(), Instant.now().plusSeconds(300), "nonce-2"), "nonce-1"))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void rejectsInvalidSignature() throws Exception {
        properties.setIssuer("http://localhost:9010");
        properties.setClientId("client-1");
        RSAKey otherKey = new RSAKeyGenerator(2048).keyID("key-1").generate();
        when(jwksClient.getRsaKey("key-1")).thenReturn(key);

        assertThatThrownBy(() -> validator.validate(token(otherKey, properties.getIssuer(),
                properties.getClientId(), Instant.now().plusSeconds(300), "nonce-1"), "nonce-1"))
                .isInstanceOf(BusinessException.class);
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
