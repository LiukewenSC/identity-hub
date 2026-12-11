package com.cu.identityhub.kernel.authentication.integration;

import com.cu.identityhub.plugin.authentication.core.VerificationCodeAuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import com.cu.identityhub.plugin.authentication.core.model.AuthCredential;
import com.cu.identityhub.plugin.authentication.core.model.AuthResult;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthTraceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthType;
import com.cu.identityhub.plugin.authentication.core.model.SendVerificationCodeRequest;
import com.cu.identityhub.plugin.authentication.core.model.VerifyVerificationCodeRequest;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.kernel.authentication.domain.AuthTrace;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.kernel.TestLoginStates;
import com.cu.identityhub.kernel.login.domain.LoginStateContext;
import com.cu.identityhub.kernel.authentication.domain.TraceStatus;
import com.cu.identityhub.host.authentication.internal.repository.AuthenticationPluginInstanceRepository;
import com.cu.identityhub.kernel.login.service.BeginAuthResult;
import com.cu.identityhub.kernel.authentication.store.AuthTraceStore;
import com.cu.identityhub.kernel.login.store.LoginStateStore;
import com.cu.identityhub.kernel.login.service.ListAuthResult;
import com.cu.identityhub.kernel.login.service.LoginInitResult;
import com.cu.identityhub.kernel.login.service.LoginService;
import com.cu.identityhub.kernel.authentication.service.AuthenticationCompletionService;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;

/**
 * 验证验证码型插件无需修改主流程即可完成发送、校验、轨迹回填与会话建立。
 *
 * @author kewen
 * @since 2026-12-07
 */
@SpringBootTest
@Import(FakeVerificationCodePluginIntegrationTest.FakePluginConfiguration.class)
class FakeVerificationCodePluginIntegrationTest {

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
    AuthenticationCompletionService completionService;
    @Autowired
    JdbcClient jdbcClient;
    @Autowired
    FakeVerificationCodePlugin fakePlugin;

    @Test
    void verificationCodePluginCompletesWithoutMainFlowChanges() {
        insertInstance();

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        LoginInitResult init = loginService.initLoginState(TestLoginStates.fixtureApplication(), TestLoginStates.fixtureAuthorizeRequest(), request, response);
        LoginStateContext context = TestLoginStates.context(loginStateStore, init.getLoginStateId());

        ListAuthResult sources = loginService.listFirstAuthns(context);
        assertThat(sources.getItems()).anySatisfy(item -> {
            assertThat(item.authenticationPluginInstanceId()).isEqualTo("fake_email_code");
            assertThat(item.authenticationPluginId()).isEqualTo("system_plugin_fake_email_code");
            assertThat(item.authType()).isEqualTo(AuthType.INLINE.name());
        });
        context = TestLoginStates.context(loginStateStore, init.getLoginStateId());

        BeginAuthResult begin = loginService.beginFirstAuth(context, "fake_email_code", null);
        AuthenticationPluginInstanceBo auth = instanceRepository
                .findByAuthenticationPluginInstanceId("fake_email_code").orElseThrow();

        int resendAfterSeconds = completionService.requestVerificationCode(
                fakePlugin, auth, begin.getTraceId(), "user@example.com");
        assertThat(resendAfterSeconds).isEqualTo(60);
        AuthTrace pending = authTraceStore.findById(begin.getTraceId()).orElseThrow().value();
        assertThat(pending.getStatus()).isEqualTo(TraceStatus.PENDING);
        assertThat(pending.isAuthSuccess()).isFalse();

        AuthResult verified = completionService.completeCredential(
                fakePlugin, auth, begin.getTraceId(),
                AuthCredential.verificationCode("user@example.com", "123456")).result();
        assertThat(verified.principal().username()).isEqualTo("admin");
        AuthTrace authenticated = authTraceStore.findById(begin.getTraceId()).orElseThrow().value();
        assertThat(authenticated.getStatus()).isEqualTo(TraceStatus.AUTHENTICATED);
        assertThat(authenticated.isAuthSuccess()).isTrue();

        loginService.finishFirstAuth(context, begin.getTraceId(), request, response);

        var finished = TestLoginStates.state(loginStateStore, init.getLoginStateId());
        assertThat(finished.getStage().name()).isEqualTo("LOGIN_COMPLETE");
        assertThat(finished.getBindSessionId()).isNotBlank();
        assertThat(authTraceStore.findById(begin.getTraceId())).isEmpty();

        assertThatThrownBy(() -> completionService.completeCredential(
                fakePlugin, auth, begin.getTraceId(),
                AuthCredential.verificationCode("user@example.com", "123456")))
                .isInstanceOf(BusinessException.class);
    }

    private void insertInstance() {
        jdbcClient.sql("""
                INSERT INTO authentication_plugin_instance
                    (id, authentication_plugin_instance_id, authentication_plugin_id, name,
                     security_level, enabled, display_order, auth_plugin_attributes, user_field_mapping,
                     create_time, update_time)
                VALUES (70002, 'fake_email_code', 'system_plugin_fake_email_code',
                        'Fake Email Code', 5, 1, 3, '{}', 'email',
                        UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000)
                """).update();
    }

    @TestConfiguration
    static class FakePluginConfiguration {

        @Bean
        FakeVerificationCodePlugin fakeVerificationCodePlugin() {
            return new FakeVerificationCodePlugin();
        }
    }

    static class FakeVerificationCodePlugin implements VerificationCodeAuthenticationPlugin {

        @Override
        public String authenticationPluginId() {
            return "system_plugin_fake_email_code";
        }

        @Override
        public String displayName() {
            return "Fake Email Code";
        }

        @Override
        public String buildAuthUrl(AuthenticationPluginInstanceView instanceView, String traceId, String redirectUri) {
            return "/fake-email-code?traceId=" + traceId
                    + "&authenticationPluginInstanceId=" + instanceView.authenticationPluginInstanceId();
        }

        @Override
        public int sendCode(SendVerificationCodeRequest request, AuthTraceView trace) {
            return 60;
        }

        @Override
        public AuthResult verifyCode(VerifyVerificationCodeRequest request, AuthTraceView trace) {
            if ("123456".equals(request.code())) {
                return AuthResult.success("admin", 30001L, "E0001", "Administrator");
            }
            throw AuthenticationException.failed(AuthenticationPluginErrors.VERIFICATION_CODE_INVALID);
        }
    }
}
