package com.example.logindemo.service.impl;

import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.model.AuthTrace;
import com.example.logindemo.model.LoginState;
import com.example.logindemo.model.LoginStage;
import com.example.logindemo.repository.AuthTraceRepository;
import com.example.logindemo.repository.LoginSessionRepository;
import com.example.logindemo.repository.LoginStateRepository;
import com.example.logindemo.repository.impl.JdbcLoginStateRepository;
import com.example.logindemo.service.BeginAuthResult;
import com.example.logindemo.service.LoginInitResult;
import com.example.logindemo.service.LoginService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证登录完成流程的账号校验、事务回滚、Cookie 延迟与 stage CAS。
 *
 * @author kewen
 * @since 2026-12-05
 */
@SpringBootTest
@Import(LoginFinishTransactionTest.TransactionTestConfiguration.class)
class LoginFinishTransactionTest {

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws Exception {
        Path database = Files.createTempFile("login-finish-transaction", ".db");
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
    AuthTraceRepository authTraceRepository;
    @Autowired
    LoginSessionRepository loginSessionRepository;
    @Autowired
    JdbcClient jdbcClient;
    @Autowired
    FailingLoginStateRepository failingLoginStateRepository;

    @BeforeEach
    void resetFailure() {
        failingLoginStateRepository.failOnUpdate = false;
        jdbcClient.sql("UPDATE ud_account SET enabled=1, locked=0, archived=0 WHERE uuid='usr_admin_001'")
                .update();
    }

    @Test
    void disabledAccountDoesNotConsumeAuthenticatedTrace() {
        PreparedFlow flow = prepareAuthenticatedFlow();
        jdbcClient.sql("UPDATE ud_account SET enabled=0 WHERE uuid='usr_admin_001'").update();
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThatThrownBy(() -> loginService.finishFirstAuth(
                flow.loginState, flow.traceId, new MockHttpServletRequest(), response))
                .isInstanceOf(BusinessException.class);

        assertThat(authTraceRepository.findById(flow.traceId).orElseThrow().getStatus().name())
                .isEqualTo("AUTHENTICATED");
        assertThat(loginStateRepository.findById(flow.loginState.getLoginStateId()).orElseThrow().getStage())
                .isEqualTo(LoginStage.WAIT_STEP1_AUTHN);
        assertThat(response.getHeader("Set-Cookie")).isNull();
    }

    @Test
    void failureAfterConsumeRollsBackTraceSessionAndCookie() {
        PreparedFlow flow = prepareAuthenticatedFlow();
        failingLoginStateRepository.failOnUpdate = true;
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThatThrownBy(() -> loginService.finishFirstAuth(
                flow.loginState, flow.traceId, new MockHttpServletRequest(), response))
                .isInstanceOf(RuntimeException.class);

        assertThat(authTraceRepository.findById(flow.traceId).orElseThrow().getStatus().name())
                .isEqualTo("AUTHENTICATED");
        assertThat(loginStateRepository.findById(flow.loginState.getLoginStateId()).orElseThrow().getStage())
                .isEqualTo(LoginStage.WAIT_STEP1_AUTHN);
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM login_session").query(Integer.class).single()).isZero();
        assertThat(response.getHeader("Set-Cookie")).isNull();
    }

    @Test
    void stageUpdateRejectsStaleSnapshot() {
        PreparedFlow flow = prepareAuthenticatedFlow();
        loginService.finishFirstAuth(flow.loginState, flow.traceId,
                new MockHttpServletRequest(), new MockHttpServletResponse());
        LoginState finished = loginStateRepository.findById(flow.loginState.getLoginStateId()).orElseThrow();

        assertThat(loginStateRepository.updateIfStage(finished, LoginStage.WAIT_STEP1_AUTHN)).isZero();
    }

    private PreparedFlow prepareAuthenticatedFlow() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        LoginInitResult init = loginService.initLoginState(null, request, response);
        LoginState loginState = loginStateRepository.findById(init.getLoginStateId()).orElseThrow();
        loginService.listFirstAuthns(loginState);
        BeginAuthResult begin = loginService.beginFirstAuth(loginState, "password", null);
        authTraceRepository.updateAuthResult(
                begin.getTraceId(), "admin", "usr_admin_001", "Administrator", null, true);
        return new PreparedFlow(loginState, begin.getTraceId());
    }

    private record PreparedFlow(LoginState loginState, String traceId) {
    }

    @TestConfiguration
    static class TransactionTestConfiguration {
        @Bean
        @Primary
        FailingLoginStateRepository failingLoginStateRepository(JdbcLoginStateRepository delegate) {
            return new FailingLoginStateRepository(delegate);
        }
    }

    static class FailingLoginStateRepository implements LoginStateRepository {

        private final JdbcLoginStateRepository delegate;
        private boolean failOnUpdate;

        FailingLoginStateRepository(JdbcLoginStateRepository delegate) {
            this.delegate = delegate;
        }

        @Override
        public void save(LoginState state) {
            delegate.save(state);
        }

        @Override
        public Optional<LoginState> findById(String loginStateId) {
            return delegate.findById(loginStateId);
        }

        @Override
        public void update(LoginState state) {
            if (failOnUpdate) {
                throw new IllegalStateException("forced login state update failure");
            }
            delegate.update(state);
        }

        @Override
        public int updateIfStage(LoginState state, LoginStage expectedStage) {
            if (failOnUpdate) {
                throw new IllegalStateException("forced login state update failure");
            }
            return delegate.updateIfStage(state, expectedStage);
        }

        @Override
        public void deleteById(String loginStateId) {
            delegate.deleteById(loginStateId);
        }
    }
}
