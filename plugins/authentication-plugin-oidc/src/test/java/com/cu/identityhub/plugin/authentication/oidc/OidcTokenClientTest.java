package com.cu.identityhub.plugin.authentication.oidc;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证授权码交换的 Basic 认证与表单参数来自实例配置。
 *
 * @author kewen
 * @since 2026-12-05
 */
class OidcTokenClientTest {

    @Test
    void exchangesCodeWithBasicAuthAndFormBody() throws Exception {
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/oauth2/token", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = """
                    {"access_token":"access-1","token_type":"Bearer","id_token":"id-token-1","expires_in":3600}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();

        try {
            String endpoint = "http://localhost:" + server.getAddress().getPort() + "/oauth2/token";
            OidcPluginConfig config = OidcPluginConfig.fromJson("""
                    {
                      "issuer":"http://localhost:9010",
                      "clientId":"client:1",
                      "clientSecret":"secret 1",
                      "redirectUri":"http://localhost:9001/callback"
                    }
                    """);
            OidcDiscoveryDocument document = new OidcDiscoveryDocument();
            document.setTokenEndpoint(endpoint);
            OidcDiscoveryClient discoveryClient = mock(OidcDiscoveryClient.class);
            when(discoveryClient.getDocument(config)).thenReturn(document);
            OidcTokenClient client = new OidcTokenClient(discoveryClient, RestClient.create());

            OidcTokenResponse response = client.exchangeCode(config, "code-1", "verifier-1");

            assertThat(response.getIdToken()).isEqualTo("id-token-1");
            assertThat(authorization.get()).startsWith("Basic ");
            String decoded = new String(Base64.getDecoder().decode(
                    authorization.get().substring("Basic ".length())), StandardCharsets.UTF_8);
            assertThat(decoded).isEqualTo("client%3A1:secret+1");
            assertThat(body.get()).contains("grant_type=authorization_code");
            assertThat(body.get()).contains("code=code-1");
            assertThat(body.get()).contains("redirect_uri=http%3A%2F%2Flocalhost%3A9001%2Fcallback");
            assertThat(body.get()).contains("code_verifier=verifier-1");
        } finally {
            server.stop(0);
        }
    }
}
