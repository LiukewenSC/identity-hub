package com.cu.sso.application.oauth2;

import com.cu.sso.application.core.model.ApplicationAuthorizeRequest;
import com.cu.sso.application.core.model.ApplicationPluginInstanceView;
import com.cu.sso.application.core.model.ApplicationPluginException;
import com.cu.sso.application.core.model.ApplicationSessionView;
import com.cu.sso.application.core.model.CrossSiteRedirectDirective;
import com.cu.sso.application.oauth2.support.OAuth2ApplicationConfigParser;
import com.cu.sso.application.oauth2.support.OAuth2AuthorizationCode;
import com.cu.sso.application.oauth2.support.OAuth2ProtocolSupport;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 OAuth2 插件授权参数解析、回调地址校验与授权码回跳。
 */
class OAuth2ApplicationPluginTest {

    @TempDir
    Path tempDir;

    private OAuth2ApplicationPlugin plugin;
    private OAuth2ProtocolSupport protocolSupport;
    private ApplicationPluginInstanceView application;

    @BeforeEach
    void setUp() throws Exception {
        Path database = Files.createTempFile(tempDir, "oauth2-plugin", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        protocolSupport = new OAuth2ProtocolSupport(dataSource, 300, 3600);
        ObjectMapper objectMapper = new ObjectMapper();
        plugin = new OAuth2ApplicationPlugin(
                protocolSupport, new OAuth2ApplicationConfigParser(objectMapper), objectMapper);
        application = new ApplicationPluginInstanceView("app_1", "demo_app", "oauth2", "Demo App",
                "{\"clientSecret\":\"demo_secret\",\"redirectUris\":[\"/sp/callback\"],\"scopes\":[\"openid\"]}");
    }

    @Test
    void parsesValidAuthorizationRequest() {
        ApplicationAuthorizeRequest request = plugin.parseAuthorizationRequest(application, Map.of(
                "response_type", "code",
                "client_id", "demo_app",
                "redirect_uri", "/sp/callback",
                "state", "s1",
                "scope", "openid"));

        assertThat(request.getRedirectUri()).isEqualTo("/sp/callback");
        assertThat(request.getHttpMethod()).isEqualTo("GET");
        assertThat(request.getParameters()).extracting("key").contains("state", "scope");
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
                application, "LS_1", "usr_1", "SS_1", "/sp/callback", "GET",
                List.of(new com.cu.sso.application.core.model.KeyValue("state", "s1"),
                        new com.cu.sso.application.core.model.KeyValue("scope", "openid")));

        CrossSiteRedirectDirective csrd = plugin.finishAuthorization(session);

        assertThat(csrd.getMethod()).isEqualTo("GET");
        assertThat(csrd.getAction()).isEqualTo("/sp/callback");
        assertThat(csrd.getParameters()).extracting("key").contains("code", "state");
        String code = csrd.getParameters().stream()
                .filter(parameter -> "code".equals(parameter.getKey()))
                .findFirst().orElseThrow().getValue();
        OAuth2AuthorizationCode stored = protocolSupport.consumeAuthorizationCode(code).orElseThrow();
        assertThat(stored.getClientId()).isEqualTo("demo_app");
        assertThat(stored.getUdAccountUuid()).isEqualTo("usr_1");
        assertThat(stored.getSessionId()).isEqualTo("SS_1");
        assertThat(stored.getProtocolData()).contains("openid");
    }

    @Test
    void defaultsToStaticSpCallbackWhenNoSpContext() {
        ApplicationSessionView session = new ApplicationSessionView(
                application, "LS_1", "usr_1", "SS_1", null, null, List.of());

        CrossSiteRedirectDirective csrd = plugin.finishAuthorization(session);

        assertThat(csrd.getAction()).isEqualTo("/sp/callback");
    }
}
