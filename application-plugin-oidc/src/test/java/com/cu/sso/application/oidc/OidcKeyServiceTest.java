package com.cu.sso.application.oidc;

import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 RS256 id_token 可被 JWKS 公钥验签，且 JWKS 不泄露私钥。
 */
class OidcKeyServiceTest {

    @Test
    void signsVerifiableIdTokenAndPublishesOnlyPublicJwks() throws Exception {
        OidcKeyService keyService = new OidcKeyService();

        String idToken = keyService.signIdToken(
                "http://localhost:9001", "user", "client", "n1", 300,
                Map.of("preferred_username", "admin"));

        SignedJWT jwt = SignedJWT.parse(idToken);
        assertThat(jwt.verify(new RSASSAVerifier(keyService.publicKey()))).isTrue();
        assertThat(jwt.getHeader().getKeyID()).isEqualTo(keyService.getKeyId());
        assertThat(jwt.getJWTClaimsSet().getIssuer()).isEqualTo("http://localhost:9001");
        assertThat(jwt.getJWTClaimsSet().getSubject()).isEqualTo("user");
        assertThat(jwt.getJWTClaimsSet().getAudience()).containsExactly("client");
        assertThat(jwt.getJWTClaimsSet().getStringClaim("nonce")).isEqualTo("n1");
        assertThat(jwt.getJWTClaimsSet().getStringClaim("preferred_username")).isEqualTo("admin");

        Map<String, Object> jwks = keyService.publicJwks();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> keys = (List<Map<String, Object>>) jwks.get("keys");
        assertThat(keys).hasSize(1);
        Map<String, Object> key = keys.get(0);
        assertThat(key).containsKeys("kty", "kid", "n", "e", "alg", "use");
        assertThat(key).doesNotContainKeys("d", "p", "q", "dp", "dq", "qi");
        assertThat(key.get("kid")).isEqualTo(keyService.getKeyId());
        assertThat(key.get("alg")).isEqualTo("RS256");
    }
}
