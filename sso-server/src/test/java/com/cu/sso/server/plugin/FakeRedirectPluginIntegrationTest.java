package com.cu.sso.server.plugin;

import com.cu.sso.plugin.core.RedirectAuthenticationPlugin;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.AuthenticationPluginInstanceView;
import com.cu.sso.plugin.core.model.AuthTraceView;
import com.cu.sso.plugin.core.model.RedirectCallbackRequest;
import com.cu.sso.server.model.AuthTrace;
import com.cu.sso.plugin.core.model.AuthType;
import com.cu.sso.server.model.AuthenticationPluginInstance;
import com.cu.sso.server.model.LoginState;
import com.cu.sso.server.repository.AuthTraceRepository;
import com.cu.sso.server.repository.AuthenticationPluginInstanceRepository;
import com.cu.sso.server.repository.LoginStateRepository;
import com.cu.sso.server.service.BeginAuthResult;
import com.cu.sso.server.service.ListAuthResult;
import com.cu.sso.server.service.LoginInitResult;
import com.cu.sso.server.service.LoginService;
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
import java.util.Optional;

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
    }

    @Autowired
    LoginService loginService;
    @Autowired
    LoginStateRepository loginStateRepository;
    @Autowired
    AuthenticationPluginInstanceRepository instanceRepository;
    @Autowired
    AuthTraceRepository authTraceRepository;
    @Autowired
    JdbcClient jdbcClient;
    @Autowired
    FakeRedirectPlugin fakePlugin;

    @Test
    void redirectPluginCompletesWithoutMainFlowChanges() {
        jdbcClient.sql("""
                INSERT INTO authentication_plugin_instance
                    (authentication_plugin_instance_uuid, authentication_plugin_instance_id, authentication_plugin_id, name,
                     security_level, enabled, display_order, auth_plugin_attributes, user_field_mapping)
                VALUES ('auth_fake_redirect', 'fake_redirect', 'system_plugin_fake_redirect',
                        'Fake Redirect', 5, 1, 3, '{"mode":"integration"}', 'username')
                """).update();

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        LoginInitResult init = loginService.initLoginState(null, request, response);
        LoginState loginState = loginStateRepository.findById(init.getLoginStateId()).orElseThrow();

        ListAuthResult sources = loginService.listFirstAuthns(loginState);
        assertThat(sources.getItems()).anySatisfy(item -> {
            assertThat(item.getAuthenticationPluginInstanceId()).isEqualTo("fake_redirect");
            assertThat(item.getAuthenticationPluginId()).isEqualTo("system_plugin_fake_redirect");
            assertThat(item.getAuthType()).isEqualTo(AuthType.REDIRECT.name());
        });

        BeginAuthResult begin = loginService.beginFirstAuth(loginState, "fake_redirect", null);
        AuthenticationPluginInstance fakeRedirectAuth = instanceRepository.findByAuthenticationPluginInstanceId("fake_redirect").orElseThrow();
        RedirectCallbackRequest callbackRequest = new RedirectCallbackRequest(
                PluginParamsConverter.toAuthenticationPluginInstanceView(fakeRedirectAuth),
                Map.of("result", "ok", "traceId", begin.getTraceId()), Map.of());
        AuthTraceView traceView = fakePlugin.resolveTraceId(callbackRequest)
                .map(traceId -> PluginParamsConverter.toTraceView(
                        authTraceRepository.findById(traceId).orElseThrow()))
                .orElseThrow();
        fakePlugin.evaluateCallback(callbackRequest, traceView);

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
        public String authenticationPluginId() {
            return "system_plugin_fake_redirect";
        }

        @Override
        public String displayName() {
            return "Fake Redirect";
        }

        @Override
        public String buildAuthUrl(AuthenticationPluginInstanceView instanceView, String traceId, String redirectUri) {
            return "/fake-redirect?traceId=" + traceId
                    + "&authenticationPluginInstanceId=" + instanceView.getAuthenticationPluginInstanceId();
        }

        @Override
        public Optional<String> resolveTraceId(RedirectCallbackRequest request) {
            return Optional.ofNullable(request.getParameters().get("traceId"));
        }

        @Override
        public AuthResult evaluateCallback(RedirectCallbackRequest request, AuthTraceView trace) {
            authTraceRepository.updateAuthResult(
                    trace.getTraceId(), "admin", "usr_admin_001", "Administrator", null, true);
            return AuthResult.success("admin", "usr_admin_001", "Administrator",
                    trace.getTraceId(), trace.getLoginStateId());
        }
    }
}
