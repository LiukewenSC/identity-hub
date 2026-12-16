package com.cu.identityhub.plugin.application.oauth2;

import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ApplicationConfigParser;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2EndpointException;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ProtocolSupport;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2TokenEndpointService;
import com.cu.identityhub.core.cache.MapCache;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 token 兑换的客户端认证、授权码绑定校验顺序、一次性消费与插件隔离。
 *
 * @author kewen
 * @since 2026-12-08
 */
class OAuth2TokenEndpointServiceTest {

    private OAuth2ProtocolSupport protocolSupport;
    private OAuth2TokenEndpointService tokenService;
    private ApplicationPluginInstanceView application;
    private ApplicationPluginInstanceView otherApplication;
    private boolean applicationEnabled = true;

    @BeforeEach
    void setUp() {
        protocolSupport = new OAuth2ProtocolSupport(new MapCache(), 300, 3600);
        application = new ApplicationPluginInstanceView("app_1", "client", "oauth2", "Demo App",
                "{\"clientSecret\":\"secret\",\"redirectUris\":[\"/callback\"],\"scopes\":[\"openid\",\"profile\"]}");
        otherApplication = new ApplicationPluginInstanceView("app_2", "other", "oauth2", "Other App",
                "{\"clientSecret\":\"other-secret\",\"redirectUris\":[\"/callback\"],\"scopes\":[\"openid\"]}");
        ApplicationRegistry registry = new ApplicationRegistry() {
            @Override
            public Optional<ApplicationPluginInstanceView> findByApplicationPluginInstanceId(String applicationId) {
                return Optional.empty();
            }

            @Override
            public Optional<ApplicationPluginInstanceView> findByApplicationPluginIdAndKey(String pluginId, String applicationKey) {
                if (!applicationEnabled || !"oauth2".equals(pluginId)) {
                    return Optional.empty();
                }
                if ("client".equals(applicationKey)) {
                    return Optional.of(application);
                }
                return "other".equals(applicationKey) ? Optional.of(otherApplication) : Optional.empty();
            }
        };
        tokenService = new OAuth2TokenEndpointService(
                protocolSupport, registry, new OAuth2ApplicationConfigParser(new ObjectMapper()),
                new ObjectMapper());
    }

    @Test
    void exchangesCodeWithFormCredentials() {
        String code = issueCode("oauth2", "client");

        var result = tokenService.exchange("oauth2", Map.of(
                "grant_type", "authorization_code",
                "code", code,
                "client_id", "client",
                "client_secret", "secret",
                "redirect_uri", "/callback"), null);

        assertThat(result.accessToken().getToken()).startsWith("AT_");
        assertThat(protocolSupport.consumeAuthorizationCode(code, "oauth2")).isEmpty();
    }

    @Test
    void wrongSecretDoesNotConsumeCode() {
        String code = issueCode("oauth2", "client");

        assertThatThrownBy(() -> tokenService.exchange("oauth2", Map.of(
                "grant_type", "authorization_code",
                "code", code,
                "client_id", "client",
                "client_secret", "wrong"), null))
                .isInstanceOf(OAuth2EndpointException.class)
                .hasMessageContaining("Invalid client_secret");

        var result = tokenService.exchange("oauth2", Map.of(
                "grant_type", "authorization_code",
                "code", code,
                "client_id", "client",
                "client_secret", "secret",
                "redirect_uri", "/callback"), null);
        assertThat(result.accessToken().getToken()).isNotBlank();
    }

    @Test
    void rejectsUnsupportedGrantType() {
        assertThatThrownBy(() -> tokenService.exchange("oauth2", Map.of(
                "grant_type", "client_credentials",
                "client_id", "client",
                "client_secret", "secret"), null))
                .isInstanceOf(OAuth2EndpointException.class)
                .hasMessageContaining("authorization_code");
    }

    @Test
    void rejectsRedirectMismatchWithoutConsumingCode() {
        String code = issueCode("oauth2", "client");

        assertThatThrownBy(() -> tokenService.exchange("oauth2", Map.of(
                "grant_type", "authorization_code",
                "code", code,
                "client_id", "client",
                "client_secret", "secret",
                "redirect_uri", "/other"), null))
                .isInstanceOf(OAuth2EndpointException.class)
                .hasMessageContaining("redirect_uri");

        var result = tokenService.exchange("oauth2", Map.of(
                "grant_type", "authorization_code",
                "code", code,
                "client_id", "client",
                "client_secret", "secret",
                "redirect_uri", "/callback"), null);
        assertThat(result.accessToken().getToken()).isNotBlank();
    }

    @Test
    void rejectsMissingRedirectUriWithoutConsumingCode() {
        String code = issueCode("oauth2", "client");

        assertThatThrownBy(() -> tokenService.exchange("oauth2", Map.of(
                "grant_type", "authorization_code",
                "code", code,
                "client_id", "client",
                "client_secret", "secret"), null))
                .isInstanceOf(OAuth2EndpointException.class)
                .hasMessageContaining("redirect_uri");

        var result = tokenService.exchange("oauth2", Map.of(
                "grant_type", "authorization_code",
                "code", code,
                "client_id", "client",
                "client_secret", "secret",
                "redirect_uri", "/callback"), null);
        assertThat(result.accessToken().getToken()).isNotBlank();
    }

    @Test
    void rejectsCrossClientExchangeWithoutConsumingCode() {
        String code = issueCode("oauth2", "other");

        assertThatThrownBy(() -> tokenService.exchange("oauth2", Map.of(
                "grant_type", "authorization_code",
                "code", code,
                "client_id", "client",
                "client_secret", "secret",
                "redirect_uri", "/callback"), null))
                .isInstanceOf(OAuth2EndpointException.class)
                .hasMessageContaining("different client");

        var result = tokenService.exchange("oauth2", Map.of(
                "grant_type", "authorization_code",
                "code", code,
                "client_id", "other",
                "client_secret", "other-secret",
                "redirect_uri", "/callback"), null);
        assertThat(result.accessToken().getToken()).isNotBlank();
    }

    @Test
    void rejectsCrossPluginExchangeWithoutConsumingCode() {
        String code = issueCode("oidc", "client");

        assertThatThrownBy(() -> tokenService.exchange("oauth2", Map.of(
                "grant_type", "authorization_code",
                "code", code,
                "client_id", "client",
                "client_secret", "secret",
                "redirect_uri", "/callback"), null))
                .isInstanceOf(OAuth2EndpointException.class)
                .hasMessageContaining("Invalid or expired");

        assertThat(protocolSupport.findAuthorizationCode(code, "oidc")).isPresent();
    }

    @Test
    void rejectsDisabledApplicationWithoutConsumingCode() {
        String code = issueCode("oauth2", "client");
        applicationEnabled = false;

        assertThatThrownBy(() -> tokenService.exchange("oauth2", Map.of(
                "grant_type", "authorization_code",
                "code", code,
                "client_id", "client",
                "client_secret", "secret",
                "redirect_uri", "/callback"), null))
                .isInstanceOf(OAuth2EndpointException.class)
                .hasMessageContaining("Unknown client_id");

        assertThat(protocolSupport.consumeAuthorizationCode(code, "oauth2")).isPresent();
    }

    @Test
    void propagatesScopeFromConsumedCodeProtocolDataToAccessToken() {
        String code = issueCodeWithProtocolData("{\"scope\":\"openid\"}");

        var result = tokenService.exchange("oauth2", Map.of(
                "grant_type", "authorization_code",
                "code", code,
                "client_id", "client",
                "client_secret", "secret",
                "redirect_uri", "/callback"), null);

        assertThat(result.accessToken().getScope()).isEqualTo("openid");
        assertThat(protocolSupport.findValidAccessToken(result.accessToken().getToken(), "oauth2"))
                .get().extracting("scope").isEqualTo("openid");
    }

    @Test
    void fallsBackToConfigDefaultScopesWhenCodeProtocolDataHasNoScope() {
        String code = issueCodeWithProtocolData("{}");

        var result = tokenService.exchange("oauth2", Map.of(
                "grant_type", "authorization_code",
                "code", code,
                "client_id", "client",
                "client_secret", "secret",
                "redirect_uri", "/callback"), null);

        assertThat(result.accessToken().getScope()).isEqualTo("openid profile");
    }

    @Test
    void fallsBackToConfigDefaultScopesWhenCodeProtocolDataIsMalformed() {
        String code = issueCodeWithProtocolData("not-json");

        var result = tokenService.exchange("oauth2", Map.of(
                "grant_type", "authorization_code",
                "code", code,
                "client_id", "client",
                "client_secret", "secret",
                "redirect_uri", "/callback"), null);

        assertThat(result.accessToken().getScope()).isEqualTo("openid profile");
    }

    private String issueCode(String applicationPluginId, String clientId) {
        return issueCodeWithProtocolData(applicationPluginId, clientId, "{}");
    }

    private String issueCodeWithProtocolData(String protocolData) {
        return issueCodeWithProtocolData("oauth2", "client", protocolData);
    }

    private String issueCodeWithProtocolData(String applicationPluginId, String clientId, String protocolData) {
        return protocolSupport.issueAuthorizationCode(
                applicationPluginId, clientId, 1L, "/callback", "state", "session", protocolData);
    }
}
