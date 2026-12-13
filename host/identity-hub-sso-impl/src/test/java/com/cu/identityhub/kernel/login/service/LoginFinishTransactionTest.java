package com.cu.identityhub.kernel.login.service;

import com.cu.identityhub.kernel.TestAuthTraces;
import com.cu.identityhub.kernel.TestLoginStates;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.kernel.login.domain.LoginState;
import com.cu.identityhub.kernel.login.domain.LoginStateContext;
import com.cu.identityhub.kernel.login.domain.LoginStage;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.host.application.domain.SystemApplicationConstant;
import com.cu.identityhub.kernel.login.service.BeginAuthResult;
import com.cu.identityhub.kernel.login.service.ListAuthResult;
import com.cu.identityhub.kernel.login.service.LoginInitResult;
import com.cu.identityhub.kernel.login.service.LoginService;
import com.cu.identityhub.kernel.authentication.store.AuthTraceStore;
import com.cu.identityhub.kernel.login.store.LoginSessionStore;
import com.cu.identityhub.kernel.login.store.LoginStateStore;
import com.cu.identityhub.test.support.MySqlTestSchema;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import jakarta.servlet.http.Cookie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证登录完成流程的账号校验、单键 CAS、authEpoch、Cookie 延迟与 fail-closed。
 *
 * @author kewen
 * @since 2026-12-05
 */
@SpringBootTest
class LoginFinishTransactionTest {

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
    AuthTraceStore authTraceStore;
    @Autowired
    LoginSessionStore loginSessionStore;
    @Autowired
    JdbcClient jdbcClient;

    @BeforeEach
    void resetAccount() {
        jdbcClient.sql("UPDATE ud_user SET enabled=1, locked=0, archived=0 WHERE employee_no='E0001'")
                .update();
        jdbcClient.sql("UPDATE ud_user_credential SET account_locked_deadline=NULL "
                        + "WHERE user_id=(SELECT id FROM ud_user WHERE employee_no='E0001')")
                .update();
    }

    @org.junit.jupiter.api.AfterEach
    void reEnablePasswordSource() {
        jdbcClient.sql("UPDATE authentication_plugin_instance SET enabled=1 WHERE authentication_plugin_instance_id='password'")
                .update();
    }

    // 无授权上下文（直接打开登录页）不得创建登录态或回退默认应用。
    @Test
    void rejectsInitWithoutApplicationContext() {
        assertThatThrownBy(() -> loginService.initLoginState(null,
                new MockHttpServletRequest(), new MockHttpServletResponse()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Application context required");
    }

    // 本期不做应用与认证源绑定：管理端与用户端登录态均列出全部已启用认证源。
    @Test
    void listsAllEnabledSourcesForBothInternalApplications() {
        List<String> adminIds = listSourceIdsFor(SystemApplicationConstant.ADMIN, "/frontend/admin/#/oidc/callback");
        List<String> portalIds = listSourceIdsFor(SystemApplicationConstant.PORTAL, "/frontend/portal/#/oidc/callback");

        assertThat(adminIds).contains("password");
        assertThat(portalIds).containsExactlyElementsOf(adminIds);
    }

    private List<String> listSourceIdsFor(String applicationId, String redirectUri) {
        ApplicationPluginInstanceView application = new ApplicationPluginInstanceView(
                applicationId, applicationId, "oidc", applicationId, "{}");
        ParsedAuthorizationRequest request = new ParsedAuthorizationRequest(redirectUri, "GET", List.of());
        LoginInitResult init = loginService.initLoginState(application, request,
                new MockHttpServletRequest(), new MockHttpServletResponse());
        ListAuthResult result = loginService.listFirstAuthns(
                TestLoginStates.context(loginStateStore, init.getLoginStateId()));
        return result.getItems().stream()
                .map(item -> item.authenticationPluginInstanceId())
                .toList();
    }

    // 管理面禁用认证源后，begin_first_auth 必须在创建轨迹前拒绝。
    @Test
    void disabledSourceIsRejectedByBeginFirstAuth() {
        LoginInitResult init = loginService.initLoginState(TestLoginStates.fixtureApplication(), TestLoginStates.fixtureAuthorizeRequest(),
                new MockHttpServletRequest(), new MockHttpServletResponse());
        LoginStateContext context = TestLoginStates.context(loginStateStore, init.getLoginStateId());
        jdbcClient.sql("UPDATE authentication_plugin_instance SET enabled=0 WHERE authentication_plugin_instance_id='password'")
                .update();

        assertThatThrownBy(() -> loginService.beginFirstAuth(context, "password", null))
                .isInstanceOf(BusinessException.class)
                .satisfies(error -> assertThat(((BusinessException) error).getCode())
                        .isEqualTo("AUTHENTICATION_PLUGIN_INSTANCE_DISABLED"));
    }

    @Test
    void disabledAccountDoesNotConsumeAuthenticatedTrace() {
        PreparedFlow flow = prepareAuthenticatedFlow();
        jdbcClient.sql("UPDATE ud_user SET enabled=0 WHERE employee_no='E0001'").update();
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThatThrownBy(() -> loginService.finishFirstAuth(
                flow.context(), flow.traceId(), new MockHttpServletRequest(), response))
                .isInstanceOf(BusinessException.class);

        assertThat(authTraceStore.findById(flow.traceId()).orElseThrow().value().getStatus().name())
                .isEqualTo("AUTHENTICATED");
        assertThat(TestLoginStates.state(loginStateStore, flow.context().state().getLoginStateId()).getStage())
                .isEqualTo(LoginStage.WAIT_STEP1_AUTHN);
        assertThat(response.getHeader("Set-Cookie")).isNull();
    }

    @Test
    void temporarilyLockedAccountIsRejectedByFinishBackstop() {
        PreparedFlow flow = prepareAuthenticatedFlow();
        long deadline = System.currentTimeMillis() / 1000 + 600;
        jdbcClient.sql("UPDATE ud_user_credential SET account_locked_deadline=:deadline "
                        + "WHERE user_id=(SELECT id FROM ud_user WHERE employee_no='E0001')")
                .param("deadline", deadline)
                .update();
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThatThrownBy(() -> loginService.finishFirstAuth(
                flow.context(), flow.traceId(), new MockHttpServletRequest(), response))
                .isInstanceOf(BusinessException.class)
                .satisfies(error -> assertThat(((BusinessException) error).getCode())
                        .isEqualTo("USER_IS_LOCKED"));

        assertThat(authTraceStore.findById(flow.traceId()).orElseThrow().value().getStatus().name())
                .isEqualTo("AUTHENTICATED");
        assertThat(response.getHeader("Set-Cookie")).isNull();
    }

    @Test
    void staleLoginStateRevisionFailsWithoutCookie() {
        PreparedFlow flow = prepareAuthenticatedFlow();
        String loginStateId = flow.context().state().getLoginStateId();

        // 写入同内容但新的 revision，使 finish 携带的 context 变成过期快照。
        LoginState cached = TestLoginStates.state(loginStateStore, loginStateId);
        loginStateStore.save(cached);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThatThrownBy(() -> loginService.finishFirstAuth(
                flow.context(), flow.traceId(), new MockHttpServletRequest(), response))
                .isInstanceOf(BusinessException.class);

        // CAS 失败不删除轨迹，也不向客户端下发会话 Cookie；残留会话只能靠 TTL 清理。
        assertThat(authTraceStore.findById(flow.traceId()).orElseThrow().value().getStatus().name())
                .isEqualTo("AUTHENTICATED");
        assertThat(response.getHeader("Set-Cookie")).isNull();
    }

    @Test
    void oldAuthEpochTraceIsRejected() {
        PreparedFlow flow = prepareAuthenticatedFlow();
        String loginStateId = flow.context().state().getLoginStateId();

        LoginState cached = TestLoginStates.state(loginStateStore, loginStateId);
        cached.setAuthEpoch(cached.getAuthEpoch() + 1);
        loginStateStore.save(cached);
        LoginStateContext fresh = TestLoginStates.context(loginStateStore, loginStateId);

        assertThatThrownBy(() -> loginService.finishFirstAuth(
                fresh, flow.traceId(), new MockHttpServletRequest(), new MockHttpServletResponse()))
                .isInstanceOf(BusinessException.class)
                .satisfies(error -> assertThat(((BusinessException) error).getCode())
                        .isEqualTo("LOGIN_TRACE_ID_EXPIRED"));
    }

    @Test
    void successfulFinishAdvancesStageAndInvalidatesOldRevision() {
        PreparedFlow flow = prepareAuthenticatedFlow();
        String loginStateId = flow.context().state().getLoginStateId();
        MockHttpServletResponse response = new MockHttpServletResponse();

        loginService.finishFirstAuth(flow.context(), flow.traceId(),
                new MockHttpServletRequest(), response);

        LoginStateContext finished = TestLoginStates.context(loginStateStore, loginStateId);
        assertThat(finished.state().getStage()).isEqualTo(LoginStage.LOGIN_COMPLETE);
        assertThat(loginStateStore.replace(finished.state(), flow.context().revision())).isFalse();
        assertThat(response.getCookie("idaas_login_session")).isNotNull();
    }

    @Test
    void fetchResultDeniedWhenAccessRevokedAfterAuthentication() {
        PreparedFlow flow = prepareAuthenticatedFlow();
        String loginStateId = flow.context().state().getLoginStateId();
        loginService.finishFirstAuth(flow.context(), flow.traceId(),
                new MockHttpServletRequest(), new MockHttpServletResponse());
        assertThat(TestLoginStates.state(loginStateStore, loginStateId).getStage())
                .isEqualTo(LoginStage.LOGIN_COMPLETE);

        jdbcClient.sql("DELETE FROM application_access_grant WHERE application_plugin_instance_id = 'demo-app'")
                .update();
        try {
            assertThatThrownBy(() -> loginService.fetchResult(
                    TestLoginStates.context(loginStateStore, loginStateId),
                    new MockHttpServletRequest(), new MockHttpServletResponse()))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("ACCESS_DENIED");
            // 拒绝不结束登录态：阶段保持 LOGIN_COMPLETE，不签发凭据。
            assertThat(TestLoginStates.state(loginStateStore, loginStateId).getStage())
                    .isEqualTo(LoginStage.LOGIN_COMPLETE);
        } finally {
            jdbcClient.sql("""
                            INSERT IGNORE INTO application_access_grant
                              (id, application_plugin_instance_id, subject, create_time, update_time)
                            VALUES (10013, 'demo-app', 'USER:E0001', 1700000000000, 1700000000000)
                            """).update();
        }
    }

    @Test
    void flowStateTablesDoNotExistInDatabase() {
        List<String> tables = jdbcClient.sql("""
                        SELECT table_name FROM information_schema.tables
                        WHERE table_schema = DATABASE()
                        """)
                .query(String.class)
                .list();

        // 登录流程状态只存在于缓存，数据库只保留用户、认证源与应用等业务表。
        assertThat(tables).doesNotContain(
                "login_state", "login_state_binding", "auth_trace", "login_session");
    }

    @Test
    void concurrentLoginsFinishAndFetchWithoutStateMixups() throws Exception {
        int concurrency = 50;
        try (ExecutorService executor = Executors.newFixedThreadPool(16)) {
            List<Callable<Void>> tasks = new ArrayList<>();
            for (int i = 0; i < concurrency; i++) {
                tasks.add(() -> {
                    LoginInitResult init = loginService.initLoginState(TestLoginStates.fixtureApplication(), TestLoginStates.fixtureAuthorizeRequest(),
                            new MockHttpServletRequest(), new MockHttpServletResponse());
                    LoginStateContext context = TestLoginStates.context(
                            loginStateStore, init.getLoginStateId());
                    loginService.listFirstAuthns(context);
                    context = TestLoginStates.context(loginStateStore, init.getLoginStateId());
                    BeginAuthResult begin = loginService.beginFirstAuth(context, "password", null);
                    TestAuthTraces.markAuthenticated(authTraceStore, begin.getTraceId(),
                            "admin", 30001L, "Administrator", null);

                    MockHttpServletResponse finishResponse = new MockHttpServletResponse();
                    loginService.finishFirstAuth(context, begin.getTraceId(),
                            new MockHttpServletRequest(), finishResponse);
                    Cookie sessionCookie = finishResponse.getCookie("idaas_login_session");

                    LoginStateContext finished = TestLoginStates.context(
                            loginStateStore, init.getLoginStateId());
                    MockHttpServletRequest fetchRequest = new MockHttpServletRequest();
                    fetchRequest.setCookies(new Cookie("idaas_login_session", sessionCookie.getValue()));
                    loginService.fetchResult(finished, fetchRequest, new MockHttpServletResponse());
                    return null;
                });
            }
            List<Future<Void>> results = executor.invokeAll(tasks, 120, TimeUnit.SECONDS);
            for (Future<Void> result : results) {
                result.get();
            }
        }
    }

    private PreparedFlow prepareAuthenticatedFlow() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        LoginInitResult init = loginService.initLoginState(TestLoginStates.fixtureApplication(), TestLoginStates.fixtureAuthorizeRequest(), request, response);
        LoginStateContext context = TestLoginStates.context(loginStateStore, init.getLoginStateId());
        loginService.listFirstAuthns(context);
        context = TestLoginStates.context(loginStateStore, init.getLoginStateId());
        BeginAuthResult begin = loginService.beginFirstAuth(context, "password", null);
        TestAuthTraces.markAuthenticated(
                authTraceStore, begin.getTraceId(), "admin", 30001L, "Administrator", null);
        return new PreparedFlow(context, begin.getTraceId());
    }

    private record PreparedFlow(LoginStateContext context, String traceId) {
    }
}
