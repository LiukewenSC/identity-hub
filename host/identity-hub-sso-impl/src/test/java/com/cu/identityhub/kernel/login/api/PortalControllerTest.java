package com.cu.identityhub.kernel.login.api;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.kernel.internalclient.InternalAppEnd;
import com.cu.identityhub.kernel.internalclient.InternalAppLoginClient;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import com.cu.identityhub.kernel.login.api.dto.SetPasswordReq;
import com.cu.identityhub.kernel.login.service.LoginService;
import com.cu.identityhub.kernel.login.service.PortalPasswordService;
import com.cu.identityhub.kernel.web.security.SessionCookieManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证自助设密端点必须凭有效门户端内会话确定归属用户。
 *
 * @author kewen
 * @since 2026-12-12
 */
class PortalControllerTest {

    private final InternalAppLoginClient loginClient = mock(InternalAppLoginClient.class);

    private final PortalPasswordService passwordService = mock(PortalPasswordService.class);

    private final PortalController controller = new PortalController(
            new SessionCookieManager(), mock(LoginService.class), loginClient, passwordService, command -> { });

    @Test
    void rejectsSetPasswordWithoutPortalSessionCookie() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/user/password");

        assertThatThrownBy(() -> controller.setPassword(new SetPasswordReq(null, "newpass12"), request))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("SESSION_NOT_FOUND");
        verify(passwordService, never())
                .setOrChangePassword(org.mockito.ArgumentMatchers.anyLong(),
                        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void rejectsSetPasswordWithUnknownPortalSession() {
        when(loginClient.validateSession(InternalAppEnd.PORTAL, "IAS_missing")).thenReturn(Optional.empty());
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/user/password");
        request.setCookies(new Cookie("ih_portal_session", "IAS_missing"));

        assertThatThrownBy(() -> controller.setPassword(new SetPasswordReq(null, "newpass12"), request))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("SESSION_NOT_FOUND");
    }

    @Test
    void delegatesToPasswordServiceWithSessionUser() {
        InternalAppSession session = new InternalAppSession();
        session.setUserId(7L);
        when(loginClient.validateSession(InternalAppEnd.PORTAL, "IAS_ok")).thenReturn(Optional.of(session));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/user/password");
        request.setCookies(new Cookie("ih_portal_session", "IAS_ok"));

        assertThat(controller.setPassword(new SetPasswordReq("oldpass12", "newpass12"), request).isSuccess())
                .isTrue();
        verify(passwordService).setOrChangePassword(7L, "oldpass12", "newpass12");
    }
}
