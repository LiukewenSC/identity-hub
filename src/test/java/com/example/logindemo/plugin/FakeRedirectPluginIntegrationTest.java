package com.example.logindemo.plugin;

import com.example.logindemo.config.AppProperties;
import com.example.logindemo.model.AuthTrace;
import com.example.logindemo.model.AuthType;
import com.example.logindemo.model.EnterpriseAuth;
import com.example.logindemo.model.LoginState;
import com.example.logindemo.repository.AuthTraceRepository;
import com.example.logindemo.repository.EnterpriseAuthRepository;
import com.example.logindemo.repository.LoginStateRepository;
import com.example.logindemo.service.BeginAuthResult;
import com.example.logindemo.service.ListAuthResult;
import com.example.logindemo.service.LoginInitResult;
import com.example.logindemo.service.LoginService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证假跳转插件无需修改主流程即可完成认证。
 *
 * @author kewen
 * @since 2026-12-05
 */
@SpringBootTest
@Import(FakeRedirectPluginIntegrationTest.FakePluginConfiguration.class)
class FakeRedirectPluginIntegrationTest {

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws Exception {
        Path database = Files.createTempFile("fake-redirect-plugin", ".db");
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + database.toAbsolutePath());
        registry.add("spring.sql.init.mode", () -> "always");
        registry.add("login-demo.oidc.issuer", () -> "http://localhost:9010");
        registry.add("login-demo.oidc.client-id", () -> "login-plugins-demo");
        registry.add("login-demo.oidc.client-secret", () -> "secret");
        registry.add("login-demo.oidc.redirect-uri",
                () -> "http://localhost:9001/api/bff/v2.0/public/authenticate/oidc/callback");
    }

    @Autowired
    LoginService loginService;
    @Autowired
    LoginStateRepository loginStateRepository;
    @Autowired
    EnterpriseAuthRepository enterpriseAuthRepository;
    @Autowired
    AuthTraceRepository authTraceRepository;
    @Autowired
    JdbcClient jdbcClient;
    @Autowired
    FakeRedirectPlugin fakePlugin;

    @Test
    void redirectPluginCompletesWithoutMainFlowChanges() {
        jdbcClient.sql("""
                INSERT INTO enterprise_auth
                    (enterprise_auth_uuid, enterprise_auth_id, auth_id, name, auth_type, security_level, enabled, display_order)
                VALUES ('auth_fake_redirect', 'fake_redirect', 'system_plugin_fake_redirect',
                        'Fake Redirect', 'REDIRECT', 5, 1, 3)
                """).update();

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        LoginInitResult init = loginService.initLoginState(null, request, response);
        LoginState loginState = loginStateRepository.findById(init.getLoginStateId()).orElseThrow();

        ListAuthResult sources = loginService.listFirstAuthns(loginState);
        assertThat(sources.getItems()).anySatisfy(item -> {
            assertThat(item.getEnterpriseAuthId()).isEqualTo("fake_redirect");
            assertThat(item.getAuthType()).isEqualTo(AuthType.REDIRECT.name());
        });

        BeginAuthResult begin = loginService.beginFirstAuth(loginState, "fake_redirect", null);
        fakePlugin.handleCallback(new RedirectCallbackRequest(
                "fake_redirect", begin.getTraceId(), Map.of("result", "ok")));

        AuthTrace trace = authTraceRepository.findById(begin.getTraceId()).orElseThrow();
        assertThat(trace.isAuthSuccess()).isTrue();
        assertThat(trace.getUserUuid()).isEqualTo("usr_admin_001");

        loginService.finishFirstAuth(loginState, begin.getTraceId(), request, response);

        LoginState finished = loginStateRepository.findById(init.getLoginStateId()).orElseThrow();
        assertThat(finished.getStage().name()).isEqualTo("LOGIN_COMPLETE");
        assertThat(finished.getBindSessionId()).isNotBlank();
        assertThat(authTraceRepository.findById(begin.getTraceId()).orElseThrow().getStatus().name())
                .isEqualTo("CONSUMED");
    }

    @TestConfiguration
    static class FakePluginConfiguration {
        @Bean
        FakeRedirectPlugin fakeRedirectPlugin(AuthTraceRepository authTraceRepository) {
            return new FakeRedirectPlugin(authTraceRepository);
        }
    }

    static class FakeRedirectPlugin implements RedirectAuthenticationPlugin {

        private final AuthTraceRepository authTraceRepository;

        FakeRedirectPlugin(AuthTraceRepository authTraceRepository) {
            this.authTraceRepository = authTraceRepository;
        }

        @Override
        public String authId() {
            return "system_plugin_fake_redirect";
        }

        @Override
        public String displayName() {
            return "Fake Redirect";
        }

        @Override
        public AuthType authType() {
            return AuthType.REDIRECT;
        }

        @Override
        public String buildAuthUrl(String traceId, String enterpriseAuthId, String redirectUri) {
            return "/fake-redirect?traceId=" + traceId;
        }

        @Override
        public AuthResult handleCallback(RedirectCallbackRequest request) {
            authTraceRepository.updateAuthResult(
                    request.getTraceId(), "admin", "usr_admin_001", "Administrator", null, true);
            return AuthResult.success("admin", "usr_admin_001", "Administrator");
        }
    }
}
