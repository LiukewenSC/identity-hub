package com.cu.sso.application.oidc;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.cu.sso.application.core.host.ApplicationRegistry;
import com.cu.sso.application.core.host.ApplicationUserDirectory;
import com.cu.sso.application.core.model.ApplicationPluginInstanceView;
import com.cu.sso.application.oauth2.support.OAuth2ApplicationConfigParser;
import com.cu.sso.application.oauth2.support.OAuth2ProtocolSupport;
import com.cu.sso.application.oauth2.support.OAuth2TokenEndpointService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 验证 OIDC 失败响应与插件日志不包含授权码、令牌、client_secret、nonce、state。
 */
class OidcSensitiveDataTest {

    @TempDir
    Path tempDir;

    @Test
    void failedTokenResponseAndLogsDoNotLeakProtocolMaterial() throws Exception {
        String secret = "super-secret";
        String nonce = "sensitive-nonce";
        String state = "sensitive-state";

        Path database = Files.createTempFile(tempDir, "oidc-sensitive", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        OAuth2ProtocolSupport protocolSupport = new OAuth2ProtocolSupport(dataSource, 300, 3600);
        ApplicationPluginInstanceView application = new ApplicationPluginInstanceView("app", "client", "oidc", "OIDC",
                "{\"clientSecret\":\"" + secret + "\",\"redirectUris\":[\"/callback\"],\"scopes\":[\"openid\"]}");
        ApplicationRegistry registry = registry(application);
        ObjectMapper objectMapper = new ObjectMapper();
        OAuth2TokenEndpointService shared = new OAuth2TokenEndpointService(
                protocolSupport, registry, new OAuth2ApplicationConfigParser(objectMapper));
        OidcKeyService keyService = new OidcKeyService();
        ApplicationUserDirectory userDirectory = uuid -> Optional.empty();
        OidcTokenService tokenService = new OidcTokenService(
                shared, protocolSupport, keyService, userDirectory, objectMapper, 300);
        MockMvc mockMvc = MockMvcBuilders
                .standaloneSetup(new OidcTokenController(tokenService))
                .build();

        String code = protocolSupport.issueAuthorizationCode("oidc", "client", "user", "/callback",
                state, "session", "{\"nonce\":\"" + nonce + "\",\"scope\":\"openid\"}");

        Logger oidcLogger = (Logger) LoggerFactory.getLogger("com.cu.sso.application.oidc");
        Logger oauth2Logger = (Logger) LoggerFactory.getLogger("com.cu.sso.application.oauth2");
        ListAppender<ILoggingEvent> oidcAppender = new ListAppender<>();
        ListAppender<ILoggingEvent> oauth2Appender = new ListAppender<>();
        oidcAppender.start();
        oauth2Appender.start();
        oidcLogger.addAppender(oidcAppender);
        oauth2Logger.addAppender(oauth2Appender);

        try {
            String response = mockMvc.perform(post("/application/oidc/token")
                            .param("grant_type", "authorization_code")
                            .param("code", code)
                            .param("client_id", "client")
                            .param("client_secret", "wrong-" + secret))
                    .andReturn().getResponse().getContentAsString();

            assertThat(response)
                    .doesNotContain(code)
                    .doesNotContain(secret)
                    .doesNotContain(nonce)
                    .doesNotContain(state)
                    .doesNotContain("id_token")
                    .doesNotContain("access_token");

            assertThat(oidcAppender.list)
                    .allSatisfy(event -> assertThat(event.getFormattedMessage())
                            .doesNotContain(code, secret, nonce, state));
            assertThat(oauth2Appender.list)
                    .allSatisfy(event -> assertThat(event.getFormattedMessage())
                            .doesNotContain(code, secret, nonce, state));
        } finally {
            oidcLogger.detachAppender(oidcAppender);
            oauth2Logger.detachAppender(oauth2Appender);
        }
    }

    private ApplicationRegistry registry(ApplicationPluginInstanceView application) {
        return new ApplicationRegistry() {
            @Override
            public Optional<ApplicationPluginInstanceView> findByApplicationPluginInstanceId(String applicationId) {
                return Optional.of(application);
            }

            @Override
            public Optional<ApplicationPluginInstanceView> findByApplicationPluginIdAndKey(String pluginId, String applicationKey) {
                return "oidc".equals(pluginId) && "client".equals(applicationKey)
                        ? Optional.of(application) : Optional.empty();
            }

            @Override
            public Optional<ApplicationPluginInstanceView> findDefault() {
                return Optional.empty();
            }
        };
    }
}
