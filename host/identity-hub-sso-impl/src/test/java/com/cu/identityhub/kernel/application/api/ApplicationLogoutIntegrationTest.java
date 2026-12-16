package com.cu.identityhub.kernel.application.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.model.LogoutAction;
import com.cu.identityhub.plugin.application.core.model.LogoutSessionView;
import com.cu.identityhub.plugin.application.core.model.ParsedLogoutRequest;
import com.cu.identityhub.host.application.ApplicationAccessDecisionService;
import com.cu.identityhub.host.authentication.AuthenticationSourceQueryService;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.kernel.application.service.ApplicationLogoutService;
import com.cu.identityhub.kernel.application.service.ApplicationSessionViewFactory;
import com.cu.identityhub.kernel.application.store.LogoutConfirmationStore;
import com.cu.identityhub.kernel.authentication.store.AuthTraceStore;
import com.cu.identityhub.kernel.config.AppProperties;
import com.cu.identityhub.kernel.login.domain.LoginSession;
import com.cu.identityhub.kernel.login.service.LoginServiceImpl;
import com.cu.identityhub.kernel.login.service.LoginStateBindingService;
import com.cu.identityhub.kernel.login.service.SpCodeCipher;
import com.cu.identityhub.kernel.login.store.LoginSessionStore;
import com.cu.identityhub.kernel.login.store.LoginStateStore;
import com.cu.identityhub.kernel.web.security.SessionCookieManager;
import com.cu.identityhub.plugin.authentication.core.PluginRegistry;
import jakarta.servlet.http.Cookie;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.ObjectMapper;

/**
 * 以真实 {@link LoginServiceImpl} 验证统一登出入口确实删除登录会话并清理会话 Cookie。
 *
 * @author kewen
 * @since 2026-12-12
 */
class ApplicationLogoutIntegrationTest {

    @AfterEach
    void clearRequestContext() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void terminateDeletesRealSessionAndClearsCookie() throws Exception {
        // 1. 内存会话存储预置当前会话（替代缓存实现，其余会话语义无关紧要）。
        InMemoryLoginSessionStore sessionStore = new InMemoryLoginSessionStore();
        LoginSession session = new LoginSession();
        session.setSessionId("SS_1");
        session.setUserId(42L);
        sessionStore.save(session);

        // 2. 真实登录服务只装配登出路径需要的协作者，其余以替身占位且不会被触达。
        SessionCookieManager cookieManager = new SessionCookieManager();
        LoginServiceImpl loginService = new LoginServiceImpl(
                mock(LoginStateStore.class),
                mock(AuthTraceStore.class),
                sessionStore,
                mock(ApplicationPluginRegistry.class),
                mock(UserDirectory.class),
                mock(ApplicationRegistry.class),
                mock(ApplicationSessionViewFactory.class),
                mock(AuthenticationSourceQueryService.class),
                mock(PluginRegistry.class),
                mock(SpCodeCipher.class),
                cookieManager,
                mock(LoginStateBindingService.class),
                new ObjectMapper(),
                mock(AppProperties.class),
                mock(ApplicationAccessDecisionService.class),
                mock(com.cu.identityhub.host.application.ApplicationInstanceQueryService.class),
                mock(com.cu.identityhub.host.userdirectory.LoginFailureService.class),
                command -> { },
                mock(com.cu.identityhub.host.file.FileStorageService.class));

        ApplicationPluginRegistry pluginRegistry = mock(ApplicationPluginRegistry.class);
        ApplicationPlugin plugin = mock(ApplicationPlugin.class);
        ApplicationRegistry applicationRegistry = mock(ApplicationRegistry.class);
        when(pluginRegistry.findByApplicationPluginId("oidc")).thenReturn(Optional.of(plugin));
        when(plugin.parseLogoutRequest(eq(applicationRegistry), any(), any(LogoutSessionView.class)))
                .thenReturn(new ParsedLogoutRequest(LogoutAction.TERMINATE, null));

        ApplicationLogoutService service = new ApplicationLogoutService(
                pluginRegistry, applicationRegistry, loginService, sessionStore, cookieManager,
                mock(LogoutConfirmationStore.class));

        // 3. 以真实 Cookie 发起请求；issuer 推导依赖请求上下文，手动装入。
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/application/oidc/logout");
        request.setCookies(new Cookie("idaas_login_session", "SS_1"));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        MockHttpServletResponse response = new MockHttpServletResponse();

        service.logout("oidc", request, response);

        // 断言：会话记录已被删除，且响应清除了会话 Cookie。
        assertThat(sessionStore.findById("SS_1")).isEmpty();
        assertThat(response.getHeaders("Set-Cookie").stream()
                .anyMatch(header -> header.startsWith("idaas_login_session="))).isTrue();
    }

    /** 内存版登录会话存储：按新 CAS 契约实现存取与删除，其余方法空转。 */
    private static final class InMemoryLoginSessionStore implements LoginSessionStore {

        /** 会话 ID → 会话记录。 */
        private final Map<String, LoginSession> sessions = new HashMap<>();

        @Override
        public void save(LoginSession session) {
            sessions.put(session.getSessionId(), session);
        }

        @Override
        public Optional<CacheEntry<LoginSession>> findById(String sessionId) {
            LoginSession session = sessions.get(sessionId);
            return session == null ? Optional.empty()
                    : Optional.of(new CacheEntry<>(session, "rev-1"));
        }

        @Override
        public boolean update(LoginSession session, String revision) {
            if (!sessions.containsKey(session.getSessionId())) {
                return false;
            }
            save(session);
            return true;
        }

        @Override
        public boolean touch(LoginSession session, String revision) {
            return update(session, revision);
        }

        @Override
        public void deleteById(String sessionId) {
            sessions.remove(sessionId);
        }

        @Override
        public void revokeAllForUser(long userId) {
            // 本用例不触达批量撤销。
        }

        @Override
        public boolean isRevoked(LoginSession session) {
            return false;
        }
    }
}
