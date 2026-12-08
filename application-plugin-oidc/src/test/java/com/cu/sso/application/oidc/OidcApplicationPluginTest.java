package com.cu.sso.application.oidc;

import com.cu.sso.application.core.model.ApplicationAuthorizeRequest;
import com.cu.sso.application.core.model.ApplicationPluginInstanceView;
import com.cu.sso.application.core.model.ApplicationPluginException;
import com.cu.sso.application.core.model.ApplicationSessionView;
import com.cu.sso.application.core.model.CrossSiteRedirectDirective;
import com.cu.sso.application.core.model.KeyValue;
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
 * 验证 OIDC 授权请求校验与授权码协议数据写入。
 */
class OidcApplicationPluginTest {

    @TempDir
    Path tempDir;

    private OidcApplicationPlugin plugin;
    private OAuth2ProtocolSupport protocolSupport;
    private ApplicationPluginInstanceView application;

    @BeforeEach
    void setUp() throws Exception {
        Path database = Files.createTempFile(tempDir, "oidc-plugin", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        protocolSupport = new OAuth2ProtocolSupport(dataSource, 300, 3600);
        ObjectMapper objectMapper = new ObjectMapper();
        OAuth2ApplicationConfigParser oauth2Parser = new OAuth2ApplicationConfigParser(objectMapper);
        OidcApplicationConfigParser configParser = new OidcApplicationConfigParser(oauth2Parser);
        plugin = new OidcApplicationPlugin(
                protocolSupport,
                new OidcAuthorizationRequestParser(configParser),
                configParser,
                objectMapper);
        application = new ApplicationPluginInstanceView("app_oidc", "client", "oidc", "OIDC App",
                "{\"clientSecret\":\"secret\",\"redirectUris\":[\"http://localhost:8080/callback\"],"
                        + "\"scopes\":[\"openid\",\"profile\",\"email\"]}");
    }

    @Test
    void parsesValidOidcAuthorizationRequest() {
        ApplicationAuthorizeRequest request = plugin.parseAuthorizationRequest(application, Map.of(
                "response_type", "code",
                "client_id", "client",
                "redirect_uri", "http://localhost:8080/callback",
                "scope", "openid profile email",
                "state", "s1",
                "nonce", "n1"));

        assertThat(request.getRedirectUri()).isEqualTo("http://localhost:8080/callback");
        assertThat(request.getParameters()).extracting("key").contains("nonce", "scope", "state");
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
                "http://localhost:8080/callback", "GET",
                List.of(new KeyValue("state", "s1"),
                        new KeyValue("scope", "openid profile"),
                        new KeyValue("nonce", "n1")));

        CrossSiteRedirectDirective csrd = plugin.finishAuthorization(session);

        assertThat(csrd.getMethod()).isEqualTo("GET");
        assertThat(csrd.getAction()).isEqualTo("http://localhost:8080/callback");
        String code = csrd.getParameters().stream()
                .filter(parameter -> "code".equals(parameter.getKey()))
                .findFirst().orElseThrow().getValue();
        OAuth2AuthorizationCode stored = protocolSupport.consumeAuthorizationCode(code).orElseThrow();
        assertThat(stored.getApplicationPluginId()).isEqualTo("oidc");
        assertThat(stored.getProtocolData()).contains("n1").contains("openid profile");
    }
}
