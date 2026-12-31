package com.cu.identityhub.kernel.login.service;

import com.cu.identityhub.cache.CacheKeyFactory;
import com.cu.identityhub.cache.internal.InMemoryCache;
import com.cu.identityhub.kernel.login.domain.LoginState;
import com.cu.identityhub.kernel.login.store.LoginBindingStore;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证登录态与 HttpOnly 浏览器 Cookie 的服务端绑定。
 *
 * @author kewen
 * @since 2026-12-05
 */
class LoginStateBindingServiceTest {

    @Test
    void bindsLoginStateToHttpOnlyBrowserCookie() {
        InMemoryCache cache = new InMemoryCache(new ObjectMapper(), 1000);
        LoginBindingStore bindingStore = new LoginBindingStore(cache, new CacheKeyFactory("ih"));
        LoginState loginState = new LoginState();
        loginState.setLoginStateId("LS_1");
        loginState.setExpiresAt(Instant.now().getEpochSecond() + 3600);
        LoginStateBindingService service = new LoginStateBindingService(bindingStore);
        MockHttpServletResponse response = new MockHttpServletResponse();

        service.bind(loginState, response);

        var cookie = response.getCookie("idaas_login_flow");
        assertThat(cookie).isNotNull();
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getPath()).isEqualTo("/");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(cookie);
        assertThat(service.verify(loginState, request)).isTrue();

        MockHttpServletRequest otherBrowser = new MockHttpServletRequest();
        otherBrowser.setCookies(new jakarta.servlet.http.Cookie("idaas_login_flow", "other-token"));
        assertThat(service.verify(loginState, otherBrowser)).isFalse();

        service.clear(loginState, new MockHttpServletResponse());
        assertThat(service.verify(loginState, request)).isFalse();
        cache.close();
    }
}
