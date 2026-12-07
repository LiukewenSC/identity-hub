package com.cu.sso.application.oauth2;

import com.cu.sso.application.core.host.ApplicationRegistry;
import com.cu.sso.application.core.model.ApplicationPluginInstanceView;
import com.cu.sso.application.oauth2.support.OAuth2ApplicationConfigParser;
import com.cu.sso.application.oauth2.support.OAuth2EndpointException;
import com.cu.sso.application.oauth2.support.OAuth2ProtocolSupport;
import com.cu.sso.application.oauth2.support.OAuth2TokenEndpointService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 token 兑换的客户端认证、授权码消费顺序与错误语义。
 */
class OAuth2TokenEndpointServiceTest {

    @TempDir
    Path tempDir;

    private OAuth2ProtocolSupport protocolSupport;
    private OAuth2TokenEndpointService tokenService;
    private ApplicationPluginInstanceView application;
    private boolean applicationEnabled = true;

    @BeforeEach
    void setUp() throws Exception {
        Path database = Files.createTempFile(tempDir, "oauth2-token-service", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        protocolSupport = new OAuth2ProtocolSupport(dataSource, 300, 3600);
        application = new ApplicationPluginInstanceView("app_1", "client", "oauth2", "Demo App",
                "{\"clientSecret\":\"secret\",\"redirectUris\":[\"/callback\"],\"scopes\":[\"openid\"]}");
        ApplicationRegistry registry = new ApplicationRegistry() {
            @Override
            public Optional<ApplicationPluginInstanceView> findByApplicationPluginInstanceId(String applicationId) {
                return Optional.empty();
            }

            @Override
            public Optional<ApplicationPluginInstanceView> findByApplicationPluginIdAndKey(String pluginId, String applicationKey) {
                return applicationEnabled && "oauth2".equals(pluginId) && "client".equals(applicationKey)
                        ? Optional.of(application) : Optional.empty();
            }

            @Override
            public Optional<ApplicationPluginInstanceView> findDefault() {
                return Optional.empty();
            }
        };
        tokenService = new OAuth2TokenEndpointService(
                protocolSupport, registry, new OAuth2ApplicationConfigParser(new ObjectMapper()));
    }

    @Test
    void exchangesCodeWithFormCredentials() {
        String code = issueCode();

        var result = tokenService.exchange("oauth2", Map.of(
                "grant_type", "authorization_code",
                "code", code,
                "client_id", "client",
                "client_secret", "secret",
                "redirect_uri", "/callback"), null);

        assertThat(result.accessToken().getToken()).startsWith("AT_");
        assertThat(protocolSupport.consumeAuthorizationCode(code)).isEmpty();
    }

    @Test
    void wrongSecretDoesNotConsumeCode() {
        String code = issueCode();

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
                "client_secret", "secret"), null);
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
    void rejectsRedirectMismatch() {
        String code = issueCode();

        assertThatThrownBy(() -> tokenService.exchange("oauth2", Map.of(
                "grant_type", "authorization_code",
                "code", code,
                "client_id", "client",
                "client_secret", "secret",
                "redirect_uri", "/other"), null))
                .isInstanceOf(OAuth2EndpointException.class)
                .hasMessageContaining("redirect_uri");
    }

    @Test
    void rejectsDisabledApplicationWithoutConsumingCode() {
        String code = issueCode();
        applicationEnabled = false;

        assertThatThrownBy(() -> tokenService.exchange("oauth2", Map.of(
                "grant_type", "authorization_code",
                "code", code,
                "client_id", "client",
                "client_secret", "secret"), null))
                .isInstanceOf(OAuth2EndpointException.class)
                .hasMessageContaining("Unknown client_id");

        assertThat(protocolSupport.consumeAuthorizationCode(code)).isPresent();
    }

    private String issueCode() {
        return protocolSupport.issueAuthorizationCode(
                "oauth2", "client", "user", "/callback", "state", "session", "{}");
    }
}
