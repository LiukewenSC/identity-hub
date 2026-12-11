package com.cu.identityhub.kernel.authentication.integration;

import com.cu.identityhub.kernel.authentication.support.PluginParamsConverter;

import com.cu.identityhub.plugin.authentication.core.RedirectAuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.model.AuthResult;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthTraceView;
import com.cu.identityhub.plugin.authentication.core.model.RedirectCallbackRequest;
import com.cu.identityhub.kernel.authentication.domain.AuthTrace;
import com.cu.identityhub.plugin.authentication.core.model.AuthType;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.kernel.TestAuthTraces;
import com.cu.identityhub.kernel.TestLoginStates;
import com.cu.identityhub.kernel.login.domain.LoginStateContext;
import com.cu.identityhub.host.authentication.internal.repository.AuthenticationPluginInstanceRepository;
import com.cu.identityhub.kernel.login.service.BeginAuthResult;
import com.cu.identityhub.kernel.authentication.store.AuthTraceStore;
import com.cu.identityhub.kernel.login.store.LoginStateStore;
import com.cu.identityhub.kernel.login.service.ListAuthResult;
import com.cu.identityhub.kernel.login.service.LoginInitResult;
import com.cu.identityhub.kernel.login.service.LoginService;
import com.cu.identityhub.test.support.MySqlTestSchema;
import org.junit.jupiter.api.AfterAll;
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

    private static final MySqlTestSchema SCHEMA = MySqlTestSchema.create();

    @org.junit.jupiter.api.BeforeAll
    static void insertFixtureApplication() {
        TestLoginStates.insertFixtureApplication(
                org.springframework.jdbc.core.simple.JdbcClient.create(SCHEMA.dataSource()));
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", SCHEMA::jdbcUrl);
        registry.add("spring.datasource.username", SCHEMA::username);
        registry.add("spring.datasource.password", SCHEMA::password);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "1");
        registry.add("spring.sql.init.mode", () -> "always");
    }

    @AfterAll
    static void dropSchema() {
        SCHEMA.close();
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
                    (id, authentication_plugin_instance_id, authentication_plugin_id, name,
                     security_level, enabled, display_order, auth_plugin_attributes, user_field_mapping,
                     create_time, update_time)
                VALUES (70001, 'fake_redirect', 'system_plugin_fake_redirect',
                        'Fake Redirect', 5, 1, 3, '{"mode":"integration"}', 'username',
                        UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000)
                """).update();

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        LoginInitResult init = loginService.initLoginState(TestLoginStates.fixtureApplication(), TestLoginStates.fixtureAuthorizeRequest(), request, response);
        LoginStateContext context = TestLoginStates.context(loginStateStore, init.getLoginStateId());

        ListAuthResult sources = loginService.listFirstAuthns(context);
        assertThat(sources.getItems()).anySatisfy(item -> {
            assertThat(item.authenticationPluginInstanceId()).isEqualTo("fake_redirect");
            assertThat(item.authenticationPluginId()).isEqualTo("system_plugin_fake_redirect");
            assertThat(item.authType()).isEqualTo(AuthType.REDIRECT.name());
        });
        context = TestLoginStates.context(loginStateStore, init.getLoginStateId());

        BeginAuthResult begin = loginService.beginFirstAuth(context, "fake_redirect", null);
        AuthenticationPluginInstanceBo fakeRedirectAuth = instanceRepository.findByAuthenticationPluginInstanceId("fake_redirect").orElseThrow();
        RedirectCallbackRequest callbackRequest = new RedirectCallbackRequest(
                PluginParamsConverter.toAuthenticationPluginInstanceView(fakeRedirectAuth),
                Map.of("result", "ok", "traceId", begin.getTraceId()), Map.of());
        AuthTraceView traceView = fakePlugin.resolveTraceId(callbackRequest)
                .map(traceId -> PluginParamsConverter.toTraceView(
                        authTraceStore.findById(traceId).orElseThrow().value()))
                .orElseThrow();
        fakePlugin.evaluateCallback(callbackRequest, traceView);
        TestAuthTraces.markAuthenticated(
                authTraceStore, begin.getTraceId(), "admin", 30001L, "Administrator", null);

        var trace = authTraceStore.findById(begin.getTraceId()).orElseThrow().value();
        assertThat(trace.isAuthSuccess()).isTrue();
        assertThat(trace.getUserId()).isEqualTo(30001L);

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
                    + "&authenticationPluginInstanceId=" + instanceView.authenticationPluginInstanceId();
        }

        @Override
        public Optional<String> resolveTraceId(RedirectCallbackRequest request) {
            return Optional.ofNullable(request.parameters().get("traceId"));
        }

        @Override
        public AuthResult evaluateCallback(RedirectCallbackRequest request, AuthTraceView trace) {
            return AuthResult.success("admin", 30001L, "E0001", "Administrator");
        }
    }
}
