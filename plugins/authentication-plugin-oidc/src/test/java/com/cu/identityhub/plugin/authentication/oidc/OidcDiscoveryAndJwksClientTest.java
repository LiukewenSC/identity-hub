package com.cu.identityhub.plugin.authentication.oidc;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 Discovery 加载与 JWKS 未知 kid 刷新。
 *
 * @author kewen
 * @since 2026-12-05
 */
class OidcDiscoveryAndJwksClientTest {

    @Test
    void loadsDiscoveryAndRefreshesJwksForUnknownKid() throws Exception {
        RSAKey key = new RSAKeyGenerator(2048).keyID("key-1").generate();
        AtomicInteger jwksRequests = new AtomicInteger();
        AtomicInteger discoveryRequests = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        String issuer = "http://localhost:" + server.getAddress().getPort();
        String jwksJson = new JWKSet(key.toPublicJWK()).toString();
        server.createContext("/.well-known/openid-configuration", exchange -> {
            discoveryRequests.incrementAndGet();
            byte[] body = ("""
                    {
                      "issuer": "%s",
                      "authorization_endpoint": "%s/oauth2/authorize",
                      "token_endpoint": "%s/oauth2/token",
                      "jwks_uri": "%s/oidc/jwks",
                      "response_types_supported": ["code"],
                      "id_token_signing_alg_values_supported": ["RS256"]
                    }
                    """).formatted(issuer, issuer, issuer, issuer).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.createContext("/oidc/jwks", exchange -> {
            jwksRequests.incrementAndGet();
            byte[] body = jwksJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();

        try {
            OidcPluginConfig config = config(issuer);
            RestClient restClient = RestClient.create();
            OidcDiscoveryClient discoveryClient = new OidcDiscoveryClient(restClient);
            OidcJwksClient jwksClient = new OidcJwksClient(discoveryClient, restClient);

            assertThat(discoveryClient.getDocument(config).getAuthorizationEndpoint())
                    .isEqualTo(issuer + "/oauth2/authorize");
            // TTL 内重复取文档走缓存，不再回源（过期后才重新拉取）。
            assertThat(discoveryClient.getDocument(config).getAuthorizationEndpoint())
                    .isEqualTo(issuer + "/oauth2/authorize");
            assertThat(discoveryRequests).hasValue(1);
            assertThat(jwksClient.getRsaKey(config, "key-1").getKeyID()).isEqualTo("key-1");
            assertThat(jwksRequests).hasValue(1);

            assertThatThrownBy(() -> jwksClient.getRsaKey(config, "missing"))
                    .isInstanceOf(AuthenticationException.class);
            assertThat(jwksRequests).hasValue(2);
            // 节流窗口内重复未知 kid 不再回源刷新（防伪造 kid 洪泛打爆 IdP）。
            assertThatThrownBy(() -> jwksClient.getRsaKey(config, "missing-again"))
                    .isInstanceOf(AuthenticationException.class);
            assertThat(jwksRequests).hasValue(2);
        } finally {
            server.stop(0);
        }
    }

    private static OidcPluginConfig config(String issuer) {
        return OidcPluginConfig.fromJson("""
                {
                  "issuer":"%s",
                  "clientId":"login-plugins-demo",
                  "clientSecret":"secret",
                  "redirectUri":"http://localhost:9001/api/bff/v2.0/public/authenticate/oidc/callback"
                }
                """.formatted(issuer));
    }
}
