package com.cu.identityhub.kernel.web.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.cu.identityhub.cache.CacheKeyFactory;
import com.cu.identityhub.cache.internal.InMemoryCache;
import com.cu.identityhub.kernel.internalclient.InternalAppEnd;
import com.cu.identityhub.kernel.internalclient.InternalAppSessionCookies;
import com.cu.identityhub.kernel.login.domain.LoginState;
import com.cu.identityhub.kernel.login.service.LoginStateBindingService;
import com.cu.identityhub.kernel.login.store.LoginBindingStore;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;

/**
 * 验证三处会话 Cookie 写入方共用统一的 Secure/SameSite 设置出口（含清理路径），
 * 且本地默认值为 SameSite=Lax、不设 Secure。
 *
 * @author kewen
 * @since 2026-12-16
 */
class SessionCookieManagerTest {

    /** 统一设置：启用 Secure 且 SameSite=Strict。 */
    private static final SessionCookieSettings STRICT_SECURE = new SessionCookieSettings(true, "Strict");

    @Test
    void sessionAndCsrfCookiesCarryUnifiedSettings() {
        SessionCookieManager manager = new SessionCookieManager(STRICT_SECURE);
        MockHttpServletResponse sessionResponse = new MockHttpServletResponse();
        manager.writeSessionCookie(sessionResponse, "SS_1");
        Cookie sessionCookie = sessionResponse.getCookie("idaas_login_session");
        assertThat(sessionCookie).isNotNull();
        assertThat(sessionResponse.getHeaders("Set-Cookie").stream()
                .anyMatch(header -> header.contains("Secure"))).isTrue();
        assertThat(sessionCookie.getAttribute("SameSite")).isEqualTo("Strict");

        MockHttpServletResponse csrfResponse = new MockHttpServletResponse();
        manager.writeCsrfCookie(csrfResponse, "csrf-1");
        Cookie csrfCookie = csrfResponse.getCookie("idaas_csrf_token");
        assertThat(csrfCookie.getAttribute("SameSite")).isEqualTo("Strict");
        assertThat(csrfResponse.getHeaders("Set-Cookie").stream()
                .anyMatch(header -> header.contains("Secure"))).isTrue();
        assertThat(csrfCookie.isHttpOnly()).isFalse();
    }

    @Test
    void clearingCookiesCarriesSameSettings() {
        SessionCookieManager manager = new SessionCookieManager(STRICT_SECURE);
        MockHttpServletResponse response = new MockHttpServletResponse();
        manager.clearAllCookies(response);

        // 清理 Cookie 属性必须与写入时一致，否则浏览器无法匹配删除原 Cookie。
        // 模拟响应的 Set-Cookie 头不渲染自定义属性，故对 Cookie 对象断言 SameSite。
        assertThat(response.getCookie("idaas_login_session").getAttribute("SameSite"))
                .isEqualTo("Strict");
        assertThat(response.getCookie("idaas_csrf_token").getAttribute("SameSite"))
                .isEqualTo("Strict");
        assertThat(response.getCookie("idaas_login_session").getMaxAge()).isZero();
        assertThat(response.getHeaders("Set-Cookie")).allSatisfy(header -> {
            assertThat(header).contains("Secure").contains("Max-Age=0");
        });
    }

    @Test
    void defaultsToLaxWithoutSecure() {
        SessionCookieManager manager = new SessionCookieManager();
        MockHttpServletResponse response = new MockHttpServletResponse();
        manager.writeSessionCookie(response, "SS_1");

        Cookie cookie = response.getCookie("idaas_login_session");
        assertThat(response.getHeaders("Set-Cookie").stream()
                .anyMatch(header -> header.contains("Secure"))).isFalse();
        assertThat(cookie.getAttribute("SameSite")).isEqualTo("Lax");
    }

    @Test
    void internalAppCookiesUseSameSettingsOnWriteAndClear() {
        MockHttpServletResponse writeResponse = new MockHttpServletResponse();
        InternalAppSessionCookies.write(writeResponse, InternalAppEnd.ADMIN, "IAS_1", STRICT_SECURE);
        Cookie written = writeResponse.getCookie("ih_admin_session");
        assertThat(writeResponse.getHeaders("Set-Cookie").stream()
                .anyMatch(header -> header.contains("Secure"))).isTrue();
        assertThat(written.getAttribute("SameSite")).isEqualTo("Strict");

        MockHttpServletResponse clearResponse = new MockHttpServletResponse();
        InternalAppSessionCookies.clear(clearResponse, InternalAppEnd.ADMIN, STRICT_SECURE);
        Cookie cleared = clearResponse.getCookie("ih_admin_session");
        assertThat(cleared.getAttribute("SameSite")).isEqualTo("Strict");
        assertThat(cleared.getMaxAge()).isZero();
        assertThat(clearResponse.getHeaders("Set-Cookie")).singleElement()
                .asString().contains("Secure").contains("Max-Age=0");
    }

    @Test
    void loginFlowBindingCookieUsesSameSettings() {
        InMemoryCache cache = new InMemoryCache(new ObjectMapper(), 1000);
        LoginStateBindingService service = new LoginStateBindingService(
                new LoginBindingStore(cache, new CacheKeyFactory("ih")), STRICT_SECURE);
        LoginState loginState = new LoginState();
        loginState.setLoginStateId("LS_1");
        loginState.setExpiresAt(Instant.now().getEpochSecond() + 3600);
        MockHttpServletResponse response = new MockHttpServletResponse();

        service.bind(loginState, response);

        Cookie cookie = response.getCookie("idaas_login_flow");
        assertThat(response.getHeaders("Set-Cookie").stream()
                .anyMatch(header -> header.contains("Secure"))).isTrue();
        assertThat(cookie.getAttribute("SameSite")).isEqualTo("Strict");
        cache.close();
    }
}
