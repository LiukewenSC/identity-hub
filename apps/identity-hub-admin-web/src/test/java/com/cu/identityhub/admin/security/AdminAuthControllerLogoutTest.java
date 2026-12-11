package com.cu.identityhub.admin.security;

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
 * 验证管理端登出同时撤销管理端会话并终止 IdP 会话（否则会被已有 IdP 会话静默重新登录）。
 *
 * @author kewen
 * @since 2026-12-11
 */
class AdminAuthControllerLogoutTest {

    @Test
    void logoutRevokesAdminSessionAndTerminatesIdpSession() {
        InternalAppLoginClient loginClient = mock(InternalAppLoginClient.class);
        LoginService loginService = mock(LoginService.class);
        AdminAuthController controller = new AdminAuthController(loginClient, loginService);

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/admin/v1/auth/logout");
        request.setCookies(new Cookie("ih_admin_session", "IAS_admin-session"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        controller.logout(request, response);

        verify(loginClient).revoke(InternalAppEnd.ADMIN, "IAS_admin-session");
        verify(loginService).logout(request, response);
        assertThat(response.getHeaders("Set-Cookie").stream()
                .anyMatch(header -> header.startsWith("ih_admin_session=")))
                .isTrue();
    }
}
