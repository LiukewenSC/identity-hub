package com.cu.identityhub.plugin.application.oidc;

import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.application.core.model.ApplicationSessionView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.plugin.application.core.model.KeyValue;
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
 * 验证 OIDC 授权请求校验与授权码协议数据写入。
 */
class OidcApplicationPluginTest {

    private OidcApplicationPlugin plugin;
    private OAuth2ProtocolSupport protocolSupport;
    private ApplicationPluginInstanceView application;

    @BeforeEach
    void setUp() {
        protocolSupport = new OAuth2ProtocolSupport(new MapCache(), 300, 3600);
        ObjectMapper objectMapper = new ObjectMapper();
        OAuth2ApplicationConfigParser oauth2Parser = new OAuth2ApplicationConfigParser(objectMapper);
        OidcApplicationConfigParser configParser = new OidcApplicationConfigParser(oauth2Parser, objectMapper);
        plugin = new OidcApplicationPlugin(
                protocolSupport,
                new OidcAuthorizationRequestParser(configParser),
                configParser,
                objectMapper,
                new OidcLogoutService(
                        new OidcSigningKeyManager(new InMemoryApplicationPluginStateService(), objectMapper),
                        configParser,
                        userId -> java.util.Optional.empty()));
        application = new ApplicationPluginInstanceView("app_oidc", "client", "oidc", "OIDC App",
                "{\"clientSecret\":\"secret\",\"redirectUris\":[\"http://localhost:8080/callback\"],"
                        + "\"scopes\":[\"openid\",\"profile\",\"email\"]}");
    }

    @Test
    void parsesValidOidcAuthorizationRequest() {
        ParsedAuthorizationRequest request = plugin.parseAuthorizationRequest(application, Map.of(
                "response_type", "code",
                "client_id", "client",
                "redirect_uri", "http://localhost:8080/callback",
                "scope", "openid profile email",
                "state", "s1",
                "nonce", "n1"));

        assertThat(request.redirectUri()).isEqualTo("http://localhost:8080/callback");
        assertThat(request.parameters()).extracting("key").contains("nonce", "scope", "state");
    }

    @Test
    void rejectsMissingOpenIdScope() {
        assertThatThrownBy(() -> plugin.parseAuthorizationRequest(application, Map.of(
                "response_type", "code",
                "client_id", "client",
                "redirect_uri", "http://localhost:8080/callback",
                "scope", "profile",
                "nonce", "n1")))
                .isInstanceOf(ApplicationPluginException.class)
                .hasMessageContaining("openid");
    }

    @Test
    void rejectsScopeOutsideAllowlistWithInvalidScope() {
        assertThatThrownBy(() -> plugin.parseAuthorizationRequest(application, Map.of(
                "response_type", "code",
                "client_id", "client",
                "redirect_uri", "http://localhost:8080/callback",
                "scope", "openid profile admin",
                "nonce", "n1")))
                .isInstanceOfSatisfying(ApplicationPluginException.class, exception ->
                        assertThat(exception.getWireCode()).isEqualTo("invalid_scope"));
    }

    @Test
    void rejectsMissingNonce() {
        assertThatThrownBy(() -> plugin.parseAuthorizationRequest(application, Map.of(
                "response_type", "code",
                "client_id", "client",
                "redirect_uri", "http://localhost:8080/callback",
                "scope", "openid")))
                .isInstanceOf(ApplicationPluginException.class)
                .hasMessageContaining("nonce");
    }

    @Test
    void rejectsUnregisteredRedirectUri() {
        assertThatThrownBy(() -> plugin.parseAuthorizationRequest(application, Map.of(
                "response_type", "code",
                "client_id", "client",
                "redirect_uri", "http://evil.example/callback",
                "scope", "openid",
                "nonce", "n1")))
                .isInstanceOf(ApplicationPluginException.class)
                .hasMessageContaining("redirect_uri");
    }

    @Test
    void finishStoresNonceAndScopeWithCode() {
        ApplicationSessionView session = new ApplicationSessionView(
                application, "LS_1", 1L, "E0001", "SS_1",
                new ParsedAuthorizationRequest("http://localhost:8080/callback", "GET",
                        List.of(new KeyValue("state", "s1"),
                                new KeyValue("scope", "openid profile"),
                                new KeyValue("nonce", "n1"))));

        CrossSiteRedirectDirective csrd = plugin.finishAuthorization(session);

        assertThat(csrd.method()).isEqualTo("GET");
        assertThat(csrd.action()).isEqualTo("http://localhost:8080/callback");
        String code = csrd.parameters().stream()
                .filter(parameter -> "code".equals(parameter.key()))
                .findFirst().orElseThrow().value();
        OAuth2AuthorizationCode stored = protocolSupport.findAuthorizationCode(code, "oidc").orElseThrow();
        assertThat(stored.getApplicationPluginId()).isEqualTo("oidc");
        assertThat(stored.getProtocolData()).contains("n1").contains("openid profile");
    }
}
