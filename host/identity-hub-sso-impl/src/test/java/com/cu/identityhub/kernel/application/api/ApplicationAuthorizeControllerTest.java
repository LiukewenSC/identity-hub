package com.cu.identityhub.kernel.application.api;

import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;

import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationSessionView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.plugin.application.core.model.KeyValue;
import com.cu.identityhub.host.application.ApplicationAccessDecisionService;
import com.cu.identityhub.host.audit.AuditEventCommand;
import com.cu.identityhub.host.audit.AuditRecorder;
import com.cu.identityhub.kernel.application.service.ApplicationAuthorizationService;
import com.cu.identityhub.kernel.application.service.ApplicationSessionViewFactory;
import com.cu.identityhub.kernel.login.domain.LoginStage;
import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.kernel.login.domain.LoginState;
import com.cu.identityhub.kernel.login.domain.LoginSteps;
import com.cu.identityhub.kernel.login.store.LoginStateStore;
import com.cu.identityhub.kernel.login.service.LoginInitResult;
import com.cu.identityhub.kernel.login.service.LoginService;
import com.cu.identityhub.kernel.login.service.LoginStateBindingService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证通用应用授权入口的插件分发、应用解析、登录态创建与快速回跳。
 */
class ApplicationAuthorizeControllerTest {

    private ApplicationPluginRegistry pluginRegistry;
    private ApplicationRegistry applicationRegistry;
    private LoginService loginService;
    private LoginStateStore loginStateStore;
    private ApplicationSessionViewFactory sessionViewFactory;
    private LoginStateBindingService loginStateBindingService;
    private ApplicationAccessDecisionService accessDecisionService;
    private ApplicationPlugin plugin;
    private ApplicationPluginInstanceView application;
    private AuditRecorder auditRecorder;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        pluginRegistry = mock(ApplicationPluginRegistry.class);
        applicationRegistry = mock(ApplicationRegistry.class);
        loginService = mock(LoginService.class);
        loginStateStore = mock(LoginStateStore.class);
        sessionViewFactory = mock(ApplicationSessionViewFactory.class);
        loginStateBindingService = mock(LoginStateBindingService.class);
        accessDecisionService = mock(ApplicationAccessDecisionService.class);
        plugin = mock(ApplicationPlugin.class);
        auditRecorder = mock(AuditRecorder.class);
        application = new ApplicationPluginInstanceView("app_oidc", "client_50d901b5844247df", "oidc",
                "OIDC App", "{}");

        ApplicationAuthorizationService service = new ApplicationAuthorizationService(
                pluginRegistry, applicationRegistry, loginService, loginStateStore,
                sessionViewFactory, loginStateBindingService, accessDecisionService, auditRecorder);
        mockMvc = MockMvcBuilders.standaloneSetup(new ApplicationAuthorizeController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void rejectsUnknownApplicationPlugin() throws Exception {
        when(pluginRegistry.findByApplicationPluginId("missing")).thenReturn(Optional.empty());

        mockMvc.perform(get("/application/missing/authorize"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("APPLICATION_PLUGIN_NOT_FOUND"));
    }

    @Test
    void rejectsUnknownApplication() throws Exception {
        when(pluginRegistry.findByApplicationPluginId("oidc")).thenReturn(Optional.of(plugin));
        when(plugin.resolveApplication(eq(applicationRegistry), any())).thenReturn(Optional.empty());

        mockMvc.perform(get("/application/oidc/authorize").param("client_id", "missing"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("APP_NOT_FOUND"));
    }

    @Test
    void createsLoginStateAndRedirectsToLoginPage() throws Exception {
        LoginState state = loginState(LoginStage.WAIT_STEP1_AUTHN);
        when(pluginRegistry.findByApplicationPluginId("oidc")).thenReturn(Optional.of(plugin));
        when(plugin.resolveApplication(eq(applicationRegistry), any())).thenReturn(Optional.of(application));
        when(plugin.parseAuthorizationRequest(eq(application), any()))
                .thenReturn(new ParsedAuthorizationRequest("/callback", "GET",
                        List.of(new KeyValue("state", "s1"))));
        when(loginService.initLoginState(eq(application), any(ParsedAuthorizationRequest.class),
                any(HttpServletRequest.class), any())).thenReturn(
                new LoginInitResult("LS_1", LoginSteps.fromLoginState(state)));

        mockMvc.perform(get("/application/oidc/authorize")
                        .param("client_id", "client_50d901b5844247df")
                        .param("redirect_uri", "/callback")
                        .param("response_type", "code"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/frontend/login/#/login?loginStateId=LS_1"));
    }

    @Test
    void existingSessionFinishesWithPluginCsrd() throws Exception {
        LoginState state = loginState(LoginStage.LOGIN_COMPLETE);
        CrossSiteRedirectDirective csrd = new CrossSiteRedirectDirective(
                "/callback", "GET", List.of(new KeyValue("code", "c1"), new KeyValue("state", "s1")), List.of());

        when(pluginRegistry.findByApplicationPluginId("oidc")).thenReturn(Optional.of(plugin));
        when(plugin.resolveApplication(eq(applicationRegistry), any())).thenReturn(Optional.of(application));
        when(plugin.parseAuthorizationRequest(eq(application), any()))
                .thenReturn(new ParsedAuthorizationRequest("/callback", "GET",
                        List.of(new KeyValue("state", "s1"))));
        when(loginService.initLoginState(eq(application), any(ParsedAuthorizationRequest.class),
                any(HttpServletRequest.class), any())).thenReturn(
                new LoginInitResult("LS_1", LoginSteps.fromLoginState(state)));
        when(loginStateStore.findById("LS_1")).thenReturn(Optional.of(new CacheEntry<>(state, "rev")));
        when(loginStateStore.replace(any(), anyString())).thenReturn(true);
        when(applicationRegistry.findByApplicationPluginInstanceId("app_oidc")).thenReturn(Optional.of(application));
        when(sessionViewFactory.from(state, application))
                .thenReturn(new ApplicationSessionView(application, "LS_1", 1L, "E0001", "SS_1",
                        new ParsedAuthorizationRequest("/callback", "GET",
                                List.of(new KeyValue("state", "s1")))));
        when(accessDecisionService.canAccess("app_oidc", "E0001")).thenReturn(true);
        when(plugin.finishAuthorization(any(ApplicationSessionView.class))).thenReturn(csrd);

        mockMvc.perform(get("/application/oidc/authorize")
                        .param("client_id", "client_50d901b5844247df")
                        .param("redirect_uri", "/callback")
                        .param("response_type", "code"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/callback?code=c1&state=s1"));

        assertThat(state.getStage()).isEqualTo(LoginStage.FINISHED);
        verify(loginStateStore).replace(state, "rev");
        verify(loginStateBindingService).clear(eq(state), any());
        org.mockito.ArgumentCaptor<AuditEventCommand> captor =
                org.mockito.ArgumentCaptor.forClass(AuditEventCommand.class);
        verify(auditRecorder).record(captor.capture());
        assertThat(captor.getValue().action()).isEqualTo("app.authorization.issued");
        assertThat(captor.getValue().outcome().name()).isEqualTo("SUCCESS");
        assertThat(captor.getValue().applicationInstanceId()).isEqualTo("app_oidc");
        assertThat(captor.getValue().loginStateId()).isEqualTo("LS_1");
    }

    @Test
    void existingSessionWithoutAccessIsDeniedBeforeIssuance() throws Exception {
        LoginState state = loginState(LoginStage.LOGIN_COMPLETE);

        when(pluginRegistry.findByApplicationPluginId("oidc")).thenReturn(Optional.of(plugin));
        when(plugin.resolveApplication(eq(applicationRegistry), any())).thenReturn(Optional.of(application));
        when(plugin.parseAuthorizationRequest(eq(application), any()))
                .thenReturn(new ParsedAuthorizationRequest("/callback", "GET",
                        List.of(new KeyValue("state", "s1"))));
        when(loginService.initLoginState(eq(application), any(ParsedAuthorizationRequest.class),
                any(HttpServletRequest.class), any())).thenReturn(
                new LoginInitResult("LS_1", LoginSteps.fromLoginState(state)));
        when(loginStateStore.findById("LS_1")).thenReturn(Optional.of(new CacheEntry<>(state, "rev")));
        when(applicationRegistry.findByApplicationPluginInstanceId("app_oidc")).thenReturn(Optional.of(application));
        when(sessionViewFactory.from(state, application))
                .thenReturn(new ApplicationSessionView(application, "LS_1", 1L, "E0001", "SS_1",
                        new ParsedAuthorizationRequest("/callback", "GET",
                                List.of(new KeyValue("state", "s1")))));
        when(accessDecisionService.canAccess("app_oidc", "E0001")).thenReturn(false);

        mockMvc.perform(get("/application/oidc/authorize")
                        .param("client_id", "client_50d901b5844247df")
                        .param("redirect_uri", "/callback")
                        .param("response_type", "code"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("APP_ACCESS_DENIED"));

        assertThat(state.getStage()).isEqualTo(LoginStage.LOGIN_COMPLETE);
        verify(plugin, org.mockito.Mockito.never()).finishAuthorization(any(ApplicationSessionView.class));
        org.mockito.ArgumentCaptor<AuditEventCommand> captor =
                org.mockito.ArgumentCaptor.forClass(AuditEventCommand.class);
        verify(auditRecorder).record(captor.capture());
        assertThat(captor.getValue().action()).isEqualTo("app.access.denied");
        assertThat(captor.getValue().outcome().name()).isEqualTo("DENIED");
        assertThat(captor.getValue().resultCode()).isEqualTo("APP_ACCESS_DENIED");
        assertThat(captor.getValue().applicationInstanceId()).isEqualTo("app_oidc");
    }

    private LoginState loginState(LoginStage stage) {
        LoginState state = new LoginState();
        state.setLoginStateId("LS_1");
        state.setStage(stage);
        state.setLoginFlow("sso");
        state.setApplicationPluginInstanceId("app_oidc");
        state.setApplicationName("OIDC App");
        state.setUserId(1L);
        state.setBindSessionId("SS_1");
        return state;
    }
}
