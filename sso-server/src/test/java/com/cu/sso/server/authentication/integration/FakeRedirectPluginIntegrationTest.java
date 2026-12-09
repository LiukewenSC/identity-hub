package com.cu.sso.server.authentication.integration;

import com.cu.sso.server.authentication.support.PluginParamsConverter;

import com.cu.sso.plugin.core.RedirectAuthenticationPlugin;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.AuthenticationPluginInstanceView;
import com.cu.sso.plugin.core.model.AuthTraceView;
import com.cu.sso.plugin.core.model.RedirectCallbackRequest;
import com.cu.sso.server.authentication.domain.AuthTrace;
import com.cu.sso.plugin.core.model.AuthType;
import com.cu.sso.server.authentication.domain.AuthenticationPluginInstance;
import com.cu.sso.server.TestAuthTraces;
import com.cu.sso.server.TestLoginStates;
import com.cu.sso.server.login.domain.LoginStateContext;
import com.cu.sso.server.authentication.repository.AuthenticationPluginInstanceRepository;
import com.cu.sso.server.login.service.BeginAuthResult;
import com.cu.sso.server.authentication.store.AuthTraceStore;
import com.cu.sso.server.login.store.LoginStateStore;
import com.cu.sso.server.login.service.ListAuthResult;
import com.cu.sso.server.login.service.LoginInitResult;
import com.cu.sso.server.login.service.LoginService;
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
    LoginStateStore loginStateStore;
    @Autowired
    AuthenticationPluginInstanceRepository instanceRepository;
    @Autowired
    AuthTraceStore authTraceStore;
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
        LoginStateContext context = TestLoginStates.context(loginStateStore, init.getLoginStateId());

        ListAuthResult sources = loginService.listFirstAuthns(context);
        assertThat(sources.getItems()).anySatisfy(item -> {
            assertThat(item.getAuthenticationPluginInstanceId()).isEqualTo("fake_redirect");
            assertThat(item.getAuthenticationPluginId()).isEqualTo("system_plugin_fake_redirect");
            assertThat(item.getAuthType()).isEqualTo(AuthType.REDIRECT.name());
        });
        context = TestLoginStates.context(loginStateStore, init.getLoginStateId());

        BeginAuthResult begin = loginService.beginFirstAuth(context, "fake_redirect", null);
        AuthenticationPluginInstance fakeRedirectAuth = instanceRepository.findByAuthenticationPluginInstanceId("fake_redirect").orElseThrow();
        RedirectCallbackRequest callbackRequest = new RedirectCallbackRequest(
                PluginParamsConverter.toAuthenticationPluginInstanceView(fakeRedirectAuth),
                Map.of("result", "ok", "traceId", begin.getTraceId()), Map.of());
        AuthTraceView traceView = fakePlugin.resolveTraceId(callbackRequest)
                .map(traceId -> PluginParamsConverter.toTraceView(
                        authTraceStore.findById(traceId).orElseThrow().value()))
                .orElseThrow();
        fakePlugin.evaluateCallback(callbackRequest, traceView);
        TestAuthTraces.markAuthenticated(
                authTraceStore, begin.getTraceId(), "admin", 1L, "Administrator", null);

        var trace = authTraceStore.findById(begin.getTraceId()).orElseThrow().value();
        assertThat(trace.isAuthSuccess()).isTrue();
        assertThat(trace.getUserId()).isEqualTo(1L);

        loginService.finishFirstAuth(context, begin.getTraceId(), request, response);

        var finished = TestLoginStates.state(loginStateStore, init.getLoginStateId());
        assertThat(finished.getStage().name()).isEqualTo("LOGIN_COMPLETE");
        assertThat(finished.getBindSessionId()).isNotBlank();
        assertThat(authTraceStore.findById(begin.getTraceId())).isEmpty();
    }

    @TestConfiguration
    static class FakePluginConfiguration {
        @Bean
        FakeRedirectPlugin fakeRedirectPlugin() {
            return new FakeRedirectPlugin();
        }
    }

    static class FakeRedirectPlugin implements RedirectAuthenticationPlugin {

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
            return AuthResult.success("admin", 1L, "E0001", "Administrator",
                    trace.getTraceId(), trace.getLoginStateId());
        }
    }
}
