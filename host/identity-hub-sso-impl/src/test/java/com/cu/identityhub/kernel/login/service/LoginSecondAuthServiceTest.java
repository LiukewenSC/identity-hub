package com.cu.identityhub.kernel.login.service;

import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.application.ApplicationAccessDecisionService;
import com.cu.identityhub.host.application.ApplicationInstanceQueryService;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.audit.AuditActions;
import com.cu.identityhub.host.audit.AuditEventCommand;
import com.cu.identityhub.host.audit.AuditOutcome;
import com.cu.identityhub.host.audit.AuditRecorder;
import com.cu.identityhub.host.authentication.AuthenticationSourceQueryService;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import com.cu.identityhub.kernel.application.service.ApplicationSessionViewFactory;
import com.cu.identityhub.kernel.authentication.domain.AuthTrace;
import com.cu.identityhub.kernel.authentication.domain.TraceStatus;
import com.cu.identityhub.kernel.authentication.store.AuthTraceStore;
import com.cu.identityhub.kernel.config.AppProperties;
import com.cu.identityhub.kernel.login.domain.LoginSession;
import com.cu.identityhub.kernel.login.domain.LoginStage;
import com.cu.identityhub.kernel.login.domain.LoginState;
import com.cu.identityhub.kernel.login.domain.LoginStateContext;
import com.cu.identityhub.kernel.login.domain.LoginSteps;
import com.cu.identityhub.kernel.login.store.LoginSessionStore;
import com.cu.identityhub.kernel.login.store.LoginStateStore;
import com.cu.identityhub.kernel.web.security.SessionCookieManager;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthType;
import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.plugin.authentication.core.AuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.PluginRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证第二步认证编排：应用要求快照、实例排除、预期身份轨迹与三方等式、回退清理。
 *
 * @author kewen
 * @since 2026-12-12
 */
class LoginSecondAuthServiceTest {

    /** 登录态缓存仓储替身。 */
    private final LoginStateStore loginStateStore = mock(LoginStateStore.class);
    /** 认证轨迹缓存仓储替身。 */
    private final AuthTraceStore authTraceStore = mock(AuthTraceStore.class);
    /** 登录会话缓存仓储替身。 */
    private final LoginSessionStore loginSessionStore = mock(LoginSessionStore.class);
    /** 用户目录替身。 */
    private final UserDirectory userDirectory = mock(UserDirectory.class);
    /** 认证源实例查询替身。 */
    private final AuthenticationSourceQueryService instanceQueryService = mock(AuthenticationSourceQueryService.class);
    /** 认证插件注册表替身。 */
    private final PluginRegistry pluginRegistry = mock(PluginRegistry.class);
    /** 应用实例查询替身。 */
    private final ApplicationInstanceQueryService applicationInstanceQueryService = mock(ApplicationInstanceQueryService.class);
    /** 审计记录替身。 */
    private final RecordingAuditRecorder auditRecorder = new RecordingAuditRecorder();

    /** 被测登录服务。 */
    private LoginServiceImpl loginService;

    @BeforeEach
    void setUp() {
        loginService = new LoginServiceImpl(
                loginStateStore,
                authTraceStore,
                loginSessionStore,
                mock(ApplicationPluginRegistry.class),
                userDirectory,
                mock(ApplicationRegistry.class),
                mock(ApplicationSessionViewFactory.class),
                instanceQueryService,
                pluginRegistry,
                mock(SpCodeCipher.class),
                new SessionCookieManager(),
                mock(LoginStateBindingService.class),
                new ObjectMapper(),
                mock(AppProperties.class),
                mock(ApplicationAccessDecisionService.class),
                applicationInstanceQueryService,
                mock(com.cu.identityhub.host.userdirectory.LoginFailureService.class),
                auditRecorder,
                mock(com.cu.identityhub.host.file.FileStorageService.class));
    }

    @Test
    void requireSecondAuthIsSnapshottedAtLoginStateCreation() {
        ApplicationPluginInstanceBo application = new ApplicationPluginInstanceBo();
        application.setApplicationPluginInstanceId("demo-app");
        application.setRequireSecondAuth(true);
        when(applicationInstanceQueryService.findEnabledByInstanceId("demo-app"))
                .thenReturn(Optional.of(application));

        loginService.initLoginState(applicationView(), authorizeRequest(),
                new MockHttpServletRequest(), new MockHttpServletResponse());

        ArgumentCaptor<LoginState> captor = ArgumentCaptor.forClass(LoginState.class);
        verify(loginStateStore).save(captor.capture());
        // 快照必须在建态瞬间定格：后续开关变更只影响新建登录，进行中的登录不追溯。
        assertThat(captor.getValue().isRequireSecondAuth()).isTrue();
    }

    @Test
    void listSecondAuthnsExcludesFirstStepInstanceAndUnsupportedPlugins() {
        LoginState state = secondStepState();
        state.setStep1AuthnSourceId("sms-code");
        when(instanceQueryService.listEnabled()).thenReturn(List.of(
                instance("sms-code", "system_plugin_sms_code"),
                instance("email-code", "system_plugin_email_code"),
                instance("password", "system_plugin_password")));
        stubPlugin("system_plugin_sms_code", true);
        stubPlugin("system_plugin_email_code", true);
        stubPlugin("system_plugin_password", false);
        when(loginStateStore.replace(any(LoginState.class), anyString())).thenReturn(true);

        ListAuthResult result = loginService.listSecondAuthns(contextOf(state));

        // 第一步已用 sms-code 必须排除，密码插件不支持第二步也必须排除，
        // 只剩邮箱实例——同源重复不构成第二种因素。
        assertThat(result.getItems()).extracting(item -> item.authenticationPluginInstanceId())
                .containsExactly("email-code");
        assertThat(state.getRequireStep2Authns()).containsExactly("email-code");
    }

    @Test
    void beginSecondAuthRejectsInstanceOutsideWhitelist() {
        LoginState state = secondStepState();
        state.setRequireStep2Authns(List.of("email-code"));
        when(instanceQueryService.findByIdIncludingDisabled("sms-code"))
                .thenReturn(Optional.of(instance("sms-code", "system_plugin_sms_code")));
        stubPlugin("system_plugin_sms_code", true);

        assertThatThrownBy(() -> loginService.beginSecondAuth(contextOf(state), "sms-code", null))
                .isInstanceOf(BusinessException.class)
                .satisfies(error -> assertThat(((BusinessException) error).getCode())
                        .isEqualTo("AUTHENTICATION_PLUGIN_INSTANCE_NOT_IN_WHITELIST"));
        verify(authTraceStore, never()).save(any(AuthTrace.class));
    }

    @Test
    void beginSecondAuthRejectsMissingWhitelist() {
        LoginState state = secondStepState();
        state.setRequireStep2Authns(null);
        when(instanceQueryService.findByIdIncludingDisabled("email-code"))
                .thenReturn(Optional.of(instance("email-code", "system_plugin_email_code")));
        stubPlugin("system_plugin_email_code", true);

        // 从未调用过 list_second_authns（白名单缺失）不得直接发起第二步认证，
        // 否则跳过列表阶段即可任意选择第二步来源。
        assertThatThrownBy(() -> loginService.beginSecondAuth(contextOf(state), "email-code", null))
                .isInstanceOf(BusinessException.class)
                .satisfies(error -> assertThat(((BusinessException) error).getCode())
                        .isEqualTo("AUTHENTICATION_PLUGIN_INSTANCE_NOT_IN_WHITELIST"));
        verify(authTraceStore, never()).save(any(AuthTrace.class));
    }

    @Test
    void beginSecondAuthRejectsEmptyWhitelist() {
        LoginState state = secondStepState();
        state.setRequireStep2Authns(List.of());
        when(instanceQueryService.findByIdIncludingDisabled("email-code"))
                .thenReturn(Optional.of(instance("email-code", "system_plugin_email_code")));
        stubPlugin("system_plugin_email_code", true);

        // 空白名单（列表阶段无可选来源）同样不得放行任意实例。
        assertThatThrownBy(() -> loginService.beginSecondAuth(contextOf(state), "email-code", null))
                .isInstanceOf(BusinessException.class)
                .satisfies(error -> assertThat(((BusinessException) error).getCode())
                        .isEqualTo("AUTHENTICATION_PLUGIN_INSTANCE_NOT_IN_WHITELIST"));
        verify(authTraceStore, never()).save(any(AuthTrace.class));
    }

    @Test
    void beginSecondAuthRejectsFirstStepInstanceEvenWhenWhitelisted() {
        LoginState state = secondStepState();
        state.setStep1AuthnSourceId("sms-code");
        // 白名单被污染成包含第一步实例时也必须拒绝：排除第一步来源独立于白名单复检。
        state.setRequireStep2Authns(List.of("sms-code"));
        when(instanceQueryService.findByIdIncludingDisabled("sms-code"))
                .thenReturn(Optional.of(instance("sms-code", "system_plugin_sms_code")));
        stubPlugin("system_plugin_sms_code", true);

        assertThatThrownBy(() -> loginService.beginSecondAuth(contextOf(state), "sms-code", null))
                .isInstanceOf(BusinessException.class)
                .satisfies(error -> assertThat(((BusinessException) error).getCode())
                        .isEqualTo("AUTHENTICATION_PLUGIN_INSTANCE_NOT_IN_WHITELIST"));
        verify(authTraceStore, never()).save(any(AuthTrace.class));
    }

    @Test
    void finishSecondAuthRejectsMissingWhitelist() {
        LoginState state = secondStepState();
        state.setRequireStep2Authns(null);
        AuthTrace trace = authenticatedSecondTrace();
        when(authTraceStore.findById("trace-2")).thenReturn(Optional.of(new CacheEntry<>(trace, "rev-1")));

        // 完成侧独立复检：即便轨迹身份三方等式成立，白名单缺失也不能完成第二步。
        assertThatThrownBy(() -> loginService.finishSecondAuth(contextOf(state), "trace-2",
                new MockHttpServletRequest(), new MockHttpServletResponse()))
                .isInstanceOf(BusinessException.class)
                .satisfies(error -> assertThat(((BusinessException) error).getCode())
                        .isEqualTo("AUTHENTICATION_PLUGIN_INSTANCE_NOT_IN_WHITELIST"));
        verify(loginStateStore, never()).replace(any(LoginState.class), anyString());
        verify(loginSessionStore, never()).save(any(LoginSession.class));
    }

    @Test
    void finishSecondAuthRejectsFirstStepInstanceEvenWhenWhitelisted() {
        LoginState state = secondStepState();
        // 第一步已用 password；轨迹实例与白名单都指向 password 时仍必须拒绝完成。
        state.setRequireStep2Authns(List.of("password"));
        AuthTrace trace = authenticatedSecondTrace();
        trace.setAuthenticationPluginInstanceId("password");
        when(authTraceStore.findById("trace-2")).thenReturn(Optional.of(new CacheEntry<>(trace, "rev-1")));

        assertThatThrownBy(() -> loginService.finishSecondAuth(contextOf(state), "trace-2",
                new MockHttpServletRequest(), new MockHttpServletResponse()))
                .isInstanceOf(BusinessException.class)
                .satisfies(error -> assertThat(((BusinessException) error).getCode())
                        .isEqualTo("AUTHENTICATION_PLUGIN_INSTANCE_NOT_IN_WHITELIST"));
        verify(loginStateStore, never()).replace(any(LoginState.class), anyString());
        verify(loginSessionStore, never()).save(any(LoginSession.class));
    }

    @Test
    void beginSecondAuthCreatesTraceCarryingExpectedUserId() {
        LoginState state = secondStepState();
        state.setRequireStep2Authns(List.of("email-code"));
        when(instanceQueryService.findByIdIncludingDisabled("email-code"))
                .thenReturn(Optional.of(instance("email-code", "system_plugin_email_code")));
        AuthenticationPlugin plugin = stubPlugin("system_plugin_email_code", true);
        when(plugin.buildAuthUrl(any(), anyString(), any())).thenReturn("/frontend/login/#/email-code?traceId=t");

        BeginAuthResult result = loginService.beginSecondAuth(contextOf(state), "email-code", null);

        ArgumentCaptor<AuthTrace> captor = ArgumentCaptor.forClass(AuthTrace.class);
        verify(authTraceStore).save(captor.capture());
        // 轨迹只携带数字预期身份，不携带地址：地址是渠道语义，应在插件发码时按身份现取。
        assertThat(captor.getValue().getExpectedUserId()).isEqualTo(42L);
        assertThat(captor.getValue().getUserId()).isNull();
        assertThat(result.getTraceId()).isEqualTo(captor.getValue().getTraceId());
    }

    @Test
    void finishSecondAuthRejectsMismatchedResultIdentity() {
        LoginState state = secondStepState();
        state.setRequireStep2Authns(List.of("email-code"));
        AuthTrace trace = authenticatedSecondTrace();
        trace.setUserId(99L);
        when(authTraceStore.findById("trace-2")).thenReturn(Optional.of(new CacheEntry<>(trace, "rev-1")));

        assertThatThrownBy(() -> loginService.finishSecondAuth(contextOf(state), "trace-2",
                new MockHttpServletRequest(), new MockHttpServletResponse()))
                .isInstanceOf(BusinessException.class);
        // 身份不一致属于终局拒绝：不能推进登录态，更不能留下新会话。
        verify(loginStateStore, never()).replace(any(LoginState.class), anyString());
        verify(loginSessionStore, never()).save(any(LoginSession.class));
    }

    @Test
    void finishSecondAuthAdvancesAndWritesSessionWhenIdentityConsistent() {
        LoginState state = secondStepState();
        state.setRequireStep2Authns(List.of("email-code"));
        AuthTrace trace = authenticatedSecondTrace();
        when(authTraceStore.findById("trace-2")).thenReturn(Optional.of(new CacheEntry<>(trace, "rev-1")));
        when(userDirectory.findById(42L)).thenReturn(Optional.of(activeUser()));
        when(loginStateStore.replace(any(LoginState.class), anyString())).thenReturn(true);

        FinishAuthResult result = loginService.finishSecondAuth(contextOf(state), "trace-2",
                new MockHttpServletRequest(), new MockHttpServletResponse());

        assertThat(result.getCurrentSteps().getStage()).isEqualTo(LoginStage.LOGIN_COMPLETE);
        assertThat(state.getStep2AuthnSourceId()).isEqualTo("email-code");
        ArgumentCaptor<LoginSession> captor = ArgumentCaptor.forClass(LoginSession.class);
        verify(loginSessionStore).save(captor.capture());
        assertThat(captor.getValue().getFirstAuthnSourceId()).isEqualTo("password");
        assertThat(captor.getValue().getSecondAuthnSourceId()).isEqualTo("email-code");
        assertThat(auditRecorder.commands)
                .anyMatch(command -> AuditActions.AUTHN_SECOND_FACTOR_SUCCEEDED.equals(command.action())
                        && command.outcome() == AuditOutcome.SUCCESS
                        && "42".equals(command.actorId()));
        assertThat(auditRecorder.commands)
                .anyMatch(command -> AuditActions.AUTHN_LOGIN_COMPLETED.equals(command.action())
                        && command.outcome() == AuditOutcome.SUCCESS);
    }

    /**
     * 记录型审计入口。
     *
     * @author kewen
     * @since 2026-12-14
     */
    private static final class RecordingAuditRecorder implements AuditRecorder {

        private final java.util.List<AuditEventCommand> commands = new java.util.ArrayList<>();

        @Override
        public void record(AuditEventCommand command) {
            commands.add(command);
        }
    }

    @Test
    void undoStep1ClearsSessionBindingAndBumpsEpoch() {
        LoginState state = secondStepState();
        state.setBindSessionId("SS_old");
        when(loginStateStore.replace(any(LoginState.class), anyString())).thenReturn(true);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("203.0.113.9");

        LoginSteps steps = loginService.undoStep1Authn(contextOf(state), request);

        // step-up 时身份来自旧会话；不清绑定则回退后用另一账号完成第一步会串到旧会话。
        assertThat(steps.getStage()).isEqualTo(LoginStage.WAIT_STEP1_AUTHN);
        assertThat(state.getBindSessionId()).isNull();
        assertThat(state.getUserId()).isNull();
        assertThat(state.getAuthEpoch()).isEqualTo(4);
        // 撤销事件须带被撤销的第一步来源与客户端 IP（清空后不可恢复，记录时点尤为关键）。
        assertThat(auditRecorder.commands).anySatisfy(command -> {
            assertThat(command.action()).isEqualTo(AuditActions.AUTHN_STEP1_UNDONE);
            assertThat(command.authnSourceInstanceId()).isEqualTo("password");
            assertThat(command.ip()).isEqualTo("203.0.113.9");
        });
    }

    private LoginState secondStepState() {
        LoginState state = new LoginState();
        state.setLoginStateId("LS_test");
        state.setStage(LoginStage.WAIT_STEP2_AUTHN);
        state.setUserId(42L);
        state.setStep1AuthnSourceId("password");
        state.setRequireSecondAuth(true);
        state.setRequire2Fa(true);
        state.setAuthEpoch(3);
        state.setExpiresAt(Long.MAX_VALUE);
        return state;
    }

    private AuthTrace authenticatedSecondTrace() {
        AuthTrace trace = new AuthTrace();
        trace.setTraceId("trace-2");
        trace.setAuthenticationPluginId("system_plugin_email_code");
        trace.setAuthenticationPluginInstanceId("email-code");
        trace.setLoginStateId("LS_test");
        trace.setStatus(TraceStatus.AUTHENTICATED);
        trace.setAuthSuccess(true);
        trace.setAuthEpoch(3);
        trace.setUserId(42L);
        trace.setExpectedUserId(42L);
        trace.setCreatedAt(1000L);
        trace.setExpiresAt(Long.MAX_VALUE);
        return trace;
    }

    private LoginStateContext contextOf(LoginState state) {
        return new LoginStateContext(state, "rev-1");
    }

    private ApplicationPluginInstanceView applicationView() {
        return new ApplicationPluginInstanceView("demo-app", "demo-app", "oidc", "Demo App", "{}");
    }

    private ParsedAuthorizationRequest authorizeRequest() {
        return new ParsedAuthorizationRequest("/callback", "GET", List.of());
    }

    private AuthenticationPluginInstanceBo instance(String instanceId, String pluginId) {
        AuthenticationPluginInstanceBo instance = new AuthenticationPluginInstanceBo();
        instance.setAuthenticationPluginInstanceId(instanceId);
        instance.setAuthenticationPluginId(pluginId);
        instance.setName(instanceId);
        instance.setSecurityLevel(5);
        instance.setEnabled(true);
        return instance;
    }

    private AuthenticationPlugin stubPlugin(String pluginId, boolean supportSecond) {
        AuthenticationPlugin plugin = mock(AuthenticationPlugin.class);
        when(plugin.authenticationPluginId()).thenReturn(pluginId);
        when(plugin.authType()).thenReturn(AuthType.INLINE);
        when(plugin.supportSecondAuth()).thenReturn(supportSecond);
        when(pluginRegistry.findByAuthenticationPluginId(pluginId)).thenReturn(Optional.of(plugin));
        return plugin;
    }

    private UserView activeUser() {
        return new UserView(42L, "E0042", "user42", "User FortyTwo",
                "u42@example.com", "13800000042", true, false, false, null);
    }
}
