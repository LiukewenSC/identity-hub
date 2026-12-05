package com.example.logindemo.oidc;

import com.example.logindemo.config.AppProperties;
import com.example.logindemo.model.OidcAuthContext;
import com.example.logindemo.service.impl.OidcProtocolContextService;
import org.junit.jupiter.api.Test;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证 OIDC 授权 URL 的协议参数。
 *
 * @author kewen
 * @since 2026-12-05
 */
class OidcAuthorizationUrlBuilderTest {

    @Test
    void buildsAuthorizationCodeRequestWithPkceS256() {
        AppProperties.Oidc properties = new AppProperties.Oidc();
        properties.setClientId("login-plugins-demo");
        properties.setRedirectUri("http://localhost:9001/api/bff/v2.0/public/authenticate/oidc/callback");
        properties.setScopes(List.of("openid", "profile", "email"));
        OidcDiscoveryDocument document = new OidcDiscoveryDocument();
        document.setAuthorizationEndpoint("http://localhost:9010/oauth2/authorize");
        OidcDiscoveryClient discoveryClient = mock(OidcDiscoveryClient.class);
        when(discoveryClient.getDocument()).thenReturn(document);
        OidcProtocolContextService protocolContextService = new OidcProtocolContextService();
        OidcAuthorizationUrlBuilder builder = new OidcAuthorizationUrlBuilder(
                properties, discoveryClient, protocolContextService);
        OidcAuthContext context = protocolContextService.createContext("trace-1", 3600);

        String url = builder.build(context);
        URI uri = URI.create(url);
        var params = UriComponentsBuilder.fromUri(uri).build().getQueryParams();

        assertThat(uri.getScheme()).isEqualTo("http");
        assertThat(uri.getHost()).isEqualTo("localhost");
        assertThat(uri.getPort()).isEqualTo(9010);
        assertThat(uri.getPath()).isEqualTo("/oauth2/authorize");
        assertThat(params.getFirst("response_type")).isEqualTo("code");
        assertThat(params.getFirst("client_id")).isEqualTo("login-plugins-demo");
        assertThat(URLDecoder.decode(params.getFirst("redirect_uri"), StandardCharsets.UTF_8))
                .isEqualTo(properties.getRedirectUri());
        assertThat(URLDecoder.decode(params.getFirst("scope"), StandardCharsets.UTF_8))
                .isEqualTo("openid profile email");
        assertThat(params.getFirst("state")).isEqualTo(context.getState());
        assertThat(params.getFirst("nonce")).isEqualTo(context.getNonce());
        assertThat(params.getFirst("code_challenge"))
                .isEqualTo(protocolContextService.codeChallenge(context.getCodeVerifier()));
        assertThat(params.getFirst("code_challenge_method")).isEqualTo("S256");
    }
}
