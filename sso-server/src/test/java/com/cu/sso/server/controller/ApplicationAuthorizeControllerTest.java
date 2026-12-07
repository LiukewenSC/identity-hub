package com.cu.sso.server.controller;

import com.cu.sso.application.core.ApplicationPlugin;
import com.cu.sso.application.core.ApplicationPluginRegistry;
import com.cu.sso.application.core.host.ApplicationRegistry;
import com.cu.sso.application.core.model.ApplicationAuthorizeRequest;
import com.cu.sso.application.core.model.ApplicationInstanceView;
import com.cu.sso.application.core.model.ApplicationSessionView;
import com.cu.sso.application.core.model.CrossSiteRedirectDirective;
import com.cu.sso.application.core.model.KeyValue;
import com.cu.sso.server.application.ApplicationAuthorizationService;
import com.cu.sso.server.application.ApplicationSessionViewFactory;
import com.cu.sso.server.application.CrossSiteRedirectDirectiveWriter;
import com.cu.sso.server.model.LoginStage;
import com.cu.sso.server.model.LoginState;
import com.cu.sso.server.model.LoginSteps;
import com.cu.sso.server.repository.LoginStateRepository;
import com.cu.sso.server.service.LoginInitResult;
import com.cu.sso.server.service.LoginService;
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
    private LoginStateRepository loginStateRepository;
    private ApplicationSessionViewFactory sessionViewFactory;
    private ApplicationPlugin plugin;
    private ApplicationInstanceView application;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        pluginRegistry = mock(ApplicationPluginRegistry.class);
        applicationRegistry = mock(ApplicationRegistry.class);
        loginService = mock(LoginService.class);
        loginStateRepository = mock(LoginStateRepository.class);
        sessionViewFactory = mock(ApplicationSessionViewFactory.class);
        plugin = mock(ApplicationPlugin.class);
        application = new ApplicationInstanceView("app_oidc", "OIDC App", "oidc",
                "client_50d901b5844247df", "{}");

        ApplicationAuthorizationService service = new ApplicationAuthorizationService(
                pluginRegistry, applicationRegistry, loginService, loginStateRepository,
                sessionViewFactory, new CrossSiteRedirectDirectiveWriter());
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
                .thenReturn(new ApplicationAuthorizeRequest("/callback", "GET",
                        List.of(new KeyValue("state", "s1"))));
        when(loginService.initLoginState(eq(application), any(ApplicationAuthorizeRequest.class),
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
        CrossSiteRedirectDirective csrd = new CrossSiteRedirectDirective();
        csrd.setAction("/callback");
        csrd.setMethod("GET");
        csrd.setParameters(List.of(new KeyValue("code", "c1"), new KeyValue("state", "s1")));

        when(pluginRegistry.findByApplicationPluginId("oidc")).thenReturn(Optional.of(plugin));
        when(plugin.resolveApplication(eq(applicationRegistry), any())).thenReturn(Optional.of(application));
        when(plugin.parseAuthorizationRequest(eq(application), any()))
                .thenReturn(new ApplicationAuthorizeRequest("/callback", "GET",
                        List.of(new KeyValue("state", "s1"))));
        when(loginService.initLoginState(eq(application), any(ApplicationAuthorizeRequest.class),
                any(HttpServletRequest.class), any())).thenReturn(
                new LoginInitResult("LS_1", LoginSteps.fromLoginState(state)));
        when(loginStateRepository.findById("LS_1")).thenReturn(Optional.of(state));
        when(applicationRegistry.findByApplicationId("app_oidc")).thenReturn(Optional.of(application));
        when(sessionViewFactory.from(state, application))
                .thenReturn(new ApplicationSessionView(application, "LS_1", "usr_1", "SS_1",
                        "/callback", "GET", List.of(new KeyValue("state", "s1"))));
        when(plugin.finishAuthorization(any(ApplicationSessionView.class))).thenReturn(csrd);

        mockMvc.perform(get("/application/oidc/authorize")
                        .param("client_id", "client_50d901b5844247df")
                        .param("redirect_uri", "/callback")
                        .param("response_type", "code"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/callback?code=c1&state=s1"));

        assertThat(state.getStage()).isEqualTo(LoginStage.FINISHED);
        verify(loginStateRepository).update(state);
    }

    private LoginState loginState(LoginStage stage) {
        LoginState state = new LoginState();
        state.setLoginStateId("LS_1");
        state.setStage(stage);
        state.setLoginFlow("sso");
        state.setApplicationId("app_oidc");
        state.setApplicationName("OIDC App");
        state.setUdAccountUuid("usr_1");
        state.setBindSessionId("SS_1");
        return state;
    }
}
