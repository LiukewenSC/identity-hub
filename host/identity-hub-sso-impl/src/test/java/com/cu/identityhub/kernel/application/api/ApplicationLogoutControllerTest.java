package com.cu.identityhub.kernel.application.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.plugin.application.core.model.KeyValue;
import com.cu.identityhub.plugin.application.core.model.LogoutAction;
import com.cu.identityhub.plugin.application.core.model.LogoutSessionView;
import com.cu.identityhub.plugin.application.core.model.ParsedLogoutRequest;
import com.cu.identityhub.cache.CacheKeyFactory;
import com.cu.identityhub.core.cache.CacheKeyHasher;
import com.cu.identityhub.cache.InMemoryCache;
import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.kernel.application.service.ApplicationLogoutService;
import com.cu.identityhub.kernel.application.store.LogoutConfirmationStore;
import com.cu.identityhub.kernel.login.domain.LoginSession;
import com.cu.identityhub.kernel.login.service.LoginService;
import com.cu.identityhub.kernel.login.store.LoginSessionStore;
import com.cu.identityhub.kernel.web.security.SessionCookieManager;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * 验证通用登出入口的插件分发、会话视图组装、确认往返与终止执行。
 *
 * @author kewen
 * @since 2026-12-12
 */
class ApplicationLogoutControllerTest {

    /** 应用插件注册表替身。 */
    private ApplicationPluginRegistry pluginRegistry;

    /** 通用应用注册表替身。 */
    private ApplicationRegistry applicationRegistry;

    /** 登录服务替身。 */
    private LoginService loginService;

    /** 登录会话存储替身。 */
    private LoginSessionStore loginSessionStore;

    /** 会话 Cookie 管理替身。 */
    private SessionCookieManager sessionCookieManager;

    /** 目标插件替身。 */
    private ApplicationPlugin plugin;

    /** 入口 MockMvc。 */
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        pluginRegistry = mock(ApplicationPluginRegistry.class);
        applicationRegistry = mock(ApplicationRegistry.class);
        loginService = mock(LoginService.class);
        loginSessionStore = mock(LoginSessionStore.class);
        sessionCookieManager = mock(SessionCookieManager.class);
        plugin = mock(ApplicationPlugin.class);

        LogoutConfirmationStore confirmationStore = new LogoutConfirmationStore(
                new InMemoryCache(new tools.jackson.databind.ObjectMapper(), 1000),
                new CacheKeyFactory("ih"), new CacheKeyHasher(""));
        ApplicationLogoutService service = new ApplicationLogoutService(
                pluginRegistry, applicationRegistry, loginService, loginSessionStore,
                sessionCookieManager, confirmationStore);
        mockMvc = MockMvcBuilders.standaloneSetup(new ApplicationLogoutController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    /** 让当前请求持有会话 SS_1（用户 42）。 */
    private void givenCurrentSession() {
        LoginSession session = new LoginSession();
        session.setSessionId("SS_1");
        session.setUserId(42L);
        when(sessionCookieManager.readSessionId(any())).thenReturn("SS_1");
        when(loginSessionStore.findById("SS_1"))
                .thenReturn(Optional.of(new CacheEntry<>(session, "rev-1")));
    }

    @Test
    void rejectsUnknownApplicationPluginWithoutTerminatingSession() throws Exception {
        when(pluginRegistry.findByApplicationPluginId("missing")).thenReturn(Optional.empty());

        mockMvc.perform(get("/application/missing/logout"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("APPLICATION_PLUGIN_NOT_FOUND"));

        verify(loginService, never()).logout(any(), any());
    }

    @Test
    void terminatesAndRedirectsWithStateWhenPluginApproves() throws Exception {
        givenCurrentSession();
        CrossSiteRedirectDirective directive = new CrossSiteRedirectDirective(
                "/", "GET", List.of(new KeyValue("state", "s1")), List.of());
        when(pluginRegistry.findByApplicationPluginId("oidc")).thenReturn(Optional.of(plugin));
        when(plugin.parseLogoutRequest(eq(applicationRegistry), any(), any(LogoutSessionView.class)))
                .thenReturn(new ParsedLogoutRequest(LogoutAction.TERMINATE, directive));

        mockMvc.perform(get("/application/oidc/logout")
                        .param("id_token_hint", "hint-value")
                        .param("state", "s1")
                        .cookie(new Cookie("idaas_login_session", "SS_1")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/?state=s1"));

        verify(loginService).logout(any(), any());
        ArgumentCaptor<LogoutSessionView> captor = ArgumentCaptor.forClass(LogoutSessionView.class);
        verify(plugin).parseLogoutRequest(eq(applicationRegistry), any(), captor.capture());
        assertThat(captor.getValue().currentUserId()).isEqualTo(42L);
        assertThat(captor.getValue().currentSessionId()).isEqualTo("SS_1");
        assertThat(captor.getValue().confirmed()).isFalse();
        assertThat(captor.getValue().httpMethod()).isEqualTo("GET");
    }

    @Test
    void confirmationRoundTripTerminatesOnlyAfterUserConfirms() throws Exception {
        givenCurrentSession();
        stubConfirmationPlugin();

        String page = mockMvc.perform(get("/application/oidc/logout").param("client_id", "identity-hub-admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("确认退出")))
                .andReturn().getResponse().getContentAsString();
        verify(loginService, never()).logout(any(), any());
        String token = extractConfirmationToken(page);

        // 回带服务端签发的确认令牌（与确认页参数一致）才算确认，终止会话。
        mockMvc.perform(post("/application/oidc/logout")
                        .param("client_id", "identity-hub-admin")
                        .param(ApplicationLogoutService.CONFIRMATION_TOKEN_PARAMETER, token))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("已退出登录")));

        verify(loginService).logout(any(), any());
    }

    @Test
    void literalConfirmedMarkerNeverCountsAsConfirmation() throws Exception {
        givenCurrentSession();
        stubConfirmationPlugin();

        // 客户端伪造字面 __logout_confirmed=true：必须按未确认处理，重新呈现确认页且不终止。
        mockMvc.perform(post("/application/oidc/logout")
                        .param("client_id", "identity-hub-admin")
                        .param("__logout_confirmed", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("确认退出")));
        verify(loginService, never()).logout(any(), any());

        // 且伪造标记不得透传为已确认事实传给插件。
        ArgumentCaptor<LogoutSessionView> captor = ArgumentCaptor.forClass(LogoutSessionView.class);
        verify(plugin).parseLogoutRequest(eq(applicationRegistry), any(), captor.capture());
        assertThat(captor.getValue().confirmed()).isFalse();
    }

    @Test
    void confirmationTokenIsSingleUseAndBoundToParameters() throws Exception {
        givenCurrentSession();
        stubConfirmationPlugin();

        String page = mockMvc.perform(get("/application/oidc/logout").param("client_id", "identity-hub-admin"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = extractConfirmationToken(page);

        // 参数被篡改（client_id 改变）时令牌绑定不匹配，按未确认处理并重新呈现确认页。
        mockMvc.perform(post("/application/oidc/logout")
                        .param("client_id", "someone-else")
                        .param(ApplicationLogoutService.CONFIRMATION_TOKEN_PARAMETER, token))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("确认退出")));
        verify(loginService, never()).logout(any(), any());

        // 同一令牌已被消费（getAndDelete），即使恢复原参数也不能重放。
        mockMvc.perform(post("/application/oidc/logout")
                        .param("client_id", "identity-hub-admin")
                        .param(ApplicationLogoutService.CONFIRMATION_TOKEN_PARAMETER, token))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("确认退出")));
        verify(loginService, never()).logout(any(), any());
    }

    /** 让插件按会话视图的确认标志返回相互对应的处置结论。 */
    private void stubConfirmationPlugin() {
        when(pluginRegistry.findByApplicationPluginId("oidc")).thenReturn(Optional.of(plugin));
        when(plugin.parseLogoutRequest(eq(applicationRegistry), any(), any(LogoutSessionView.class)))
                .thenAnswer(invocation -> {
                    LogoutSessionView view = invocation.getArgument(2);
                    return view.confirmed()
                            ? new ParsedLogoutRequest(LogoutAction.TERMINATE, null)
                            : new ParsedLogoutRequest(LogoutAction.REQUIRE_CONFIRMATION, null);
                });
    }

    /** 从确认页 HTML 中提取服务端签发的确认令牌（隐藏字段值）。 */
    private String extractConfirmationToken(String page) {
        var matcher = java.util.regex.Pattern
                .compile("name=\"__logout_confirmation_token\" value=\"([^\"]+)\"")
                .matcher(page);
        assertThat(matcher.find()).as("确认页应携带服务端签发的确认令牌").isTrue();
        return matcher.group(1);
    }

    @Test
    void unsupportedPluginIsRejectedWithoutTerminatingSession() throws Exception {
        givenCurrentSession();
        when(pluginRegistry.findByApplicationPluginId("oauth2")).thenReturn(Optional.of(plugin));
        when(plugin.parseLogoutRequest(eq(applicationRegistry), any(), any(LogoutSessionView.class)))
                .thenThrow(new ApplicationPluginException(
                        ApplicationPluginErrorCode.UNSUPPORTED_LOGOUT,
                        "unsupported_logout",
                        "Logout is not supported by this plugin"));

        mockMvc.perform(get("/application/oauth2/logout"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("unsupported_logout"));

        verify(loginService, never()).logout(any(), any());
    }

    @Test
    void samlPathDispatchesToSameEntry() throws Exception {
        givenCurrentSession();
        when(pluginRegistry.findByApplicationPluginId("saml")).thenReturn(Optional.of(plugin));
        when(plugin.parseLogoutRequest(eq(applicationRegistry), any(), any(LogoutSessionView.class)))
                .thenReturn(new ParsedLogoutRequest(LogoutAction.TERMINATE, null));

        mockMvc.perform(get("/application/saml/logout").param("SAMLRequest", "request-value"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("已退出登录")));

        verify(loginService).logout(any(), any());
    }
}
