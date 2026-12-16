package com.cu.identityhub.plugin.application.oauth2;

import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.application.core.model.ApplicationSessionView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ApplicationConfigParser;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2AuthorizationCode;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ProtocolSupport;
import com.cu.identityhub.core.cache.MapCache;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 OAuth2 插件授权参数解析、回调地址校验与授权码回跳。
 */
class OAuth2ApplicationPluginTest {

    private OAuth2ApplicationPlugin plugin;
    private OAuth2ProtocolSupport protocolSupport;
    private ApplicationPluginInstanceView application;

    @BeforeEach
    void setUp() {
        protocolSupport = new OAuth2ProtocolSupport(new MapCache(), 300, 3600);
        ObjectMapper objectMapper = new ObjectMapper();
        plugin = new OAuth2ApplicationPlugin(
                protocolSupport, new OAuth2ApplicationConfigParser(objectMapper), objectMapper);
        application = new ApplicationPluginInstanceView("app_1", "demo_app", "oauth2", "Demo App",
                "{\"clientSecret\":\"demo_secret\",\"redirectUris\":[\"/sp/callback\"],\"scopes\":[\"openid\"]}");
    }

    @Test
    void parsesValidAuthorizationRequest() {
        ParsedAuthorizationRequest request = plugin.parseAuthorizationRequest(application, Map.of(
                "response_type", "code",
                "client_id", "demo_app",
                "redirect_uri", "/sp/callback",
                "state", "s1",
                "scope", "openid"));

        assertThat(request.redirectUri()).isEqualTo("/sp/callback");
        assertThat(request.httpMethod()).isEqualTo("GET");
        assertThat(request.parameters()).extracting("key").contains("state", "scope");
    }

    @Test
    void rejectsScopeOutsideAllowlistWithInvalidScope() {
        assertThatThrownBy(() -> plugin.parseAuthorizationRequest(application, Map.of(
                "response_type", "code",
                "client_id", "demo_app",
                "redirect_uri", "/sp/callback",
                "scope", "openid admin")))
                .isInstanceOfSatisfying(ApplicationPluginException.class, exception ->
                        assertThat(exception.getWireCode()).isEqualTo("invalid_scope"));
    }

    @Test
    void allowsAuthorizationRequestWithoutScope() {
        ParsedAuthorizationRequest request = plugin.parseAuthorizationRequest(application, Map.of(
                "response_type", "code",
                "client_id", "demo_app",
                "redirect_uri", "/sp/callback"));

        assertThat(request.redirectUri()).isEqualTo("/sp/callback");
    }

    @Test
    void rejectsUnregisteredRedirectUri() {
        assertThatThrownBy(() -> plugin.parseAuthorizationRequest(application, Map.of(
                "response_type", "code",
                "client_id", "demo_app",
                "redirect_uri", "https://evil.example/callback")))
                .isInstanceOf(ApplicationPluginException.class)
                .hasMessageContaining("redirect_uri");
    }

    @Test
    void rejectsUnsupportedResponseType() {
        assertThatThrownBy(() -> plugin.parseAuthorizationRequest(application, Map.of(
                "response_type", "token",
                "client_id", "demo_app",
                "redirect_uri", "/sp/callback")))
                .isInstanceOf(ApplicationPluginException.class)
                .hasMessageContaining("response_type");
    }

    @Test
    void issuesCodeAndBuildsGetCsrd() {
        ApplicationSessionView session = new ApplicationSessionView(
                application, "LS_1", 1L, "E0001", "SS_1",
                new ParsedAuthorizationRequest("/sp/callback", "GET",
                        List.of(new com.cu.identityhub.plugin.application.core.model.KeyValue("state", "s1"),
                                new com.cu.identityhub.plugin.application.core.model.KeyValue("scope", "openid"))));

        CrossSiteRedirectDirective csrd = plugin.finishAuthorization(session);

        assertThat(csrd.method()).isEqualTo("GET");
        assertThat(csrd.action()).isEqualTo("/sp/callback");
        assertThat(csrd.parameters()).extracting("key").contains("code", "state");
        String code = csrd.parameters().stream()
                .filter(parameter -> "code".equals(parameter.key()))
                .findFirst().orElseThrow().value();
        OAuth2AuthorizationCode stored = protocolSupport.findAuthorizationCode(code, "oauth2").orElseThrow();
        assertThat(stored.getClientId()).isEqualTo("demo_app");
        assertThat(stored.getUserId()).isEqualTo(1L);
        assertThat(stored.getSessionId()).isEqualTo("SS_1");
        assertThat(stored.getProtocolData()).contains("openid");
    }

    @Test
    void defaultsToStaticSpCallbackWhenNoSpContext() {
        ApplicationSessionView session = new ApplicationSessionView(
                application, "LS_1", 1L, "E0001", "SS_1",
                new ParsedAuthorizationRequest(null, null, List.of()));

        CrossSiteRedirectDirective csrd = plugin.finishAuthorization(session);

        assertThat(csrd.action()).isEqualTo("/sp/callback");
    }
}
