package com.cu.identityhub.portal.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.cu.identityhub.kernel.internalclient.InternalAppEnd;
import com.cu.identityhub.kernel.internalclient.InternalAppLoginClient;
import com.cu.identityhub.kernel.login.service.LoginService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 验证门户登出同时撤销门户会话并终止 IdP 会话（否则会被已有 IdP 会话静默重新登录）。
 *
 * @author kewen
 * @since 2026-12-11
 */
class PortalAuthControllerLogoutTest {

    @Test
    void logoutRevokesPortalSessionAndTerminatesIdpSession() {
        InternalAppLoginClient loginClient = mock(InternalAppLoginClient.class);
        LoginService loginService = mock(LoginService.class);
        PortalAuthController controller = new PortalAuthController(loginClient, loginService);

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/portal/v1/auth/logout");
        request.setCookies(new Cookie("ih_portal_session", "IAS_portal-session"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        controller.logout(request, response);

        verify(loginClient).revoke(InternalAppEnd.PORTAL, "IAS_portal-session");
        verify(loginService).logout(request, response);
        assertThat(response.getHeaders("Set-Cookie").stream()
                .anyMatch(header -> header.startsWith("ih_portal_session=")))
                .isTrue();
    }
}
