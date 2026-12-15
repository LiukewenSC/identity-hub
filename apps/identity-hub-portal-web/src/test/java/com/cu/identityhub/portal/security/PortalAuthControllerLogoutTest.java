package com.cu.identityhub.portal.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.kernel.internalclient.InternalAppEnd;
import com.cu.identityhub.kernel.internalclient.InternalAppLoginClient;
import com.cu.identityhub.portal.security.dto.PortalLogoutResp;
import com.cu.identityhub.portal.user.PortalAvatarService;
import jakarta.servlet.http.Cookie;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 验证门户登出先生成标准 OP 登出地址再撤销门户会话（不再直调宿主登录服务）。
 *
 * @author kewen
 * @since 2026-12-11
 */
class PortalAuthControllerLogoutTest {

    @Test
    void logoutReturnsStandardLogoutUrlAndRevokesPortalSessionAfterBuildingIt() {
        InternalAppLoginClient loginClient = mock(InternalAppLoginClient.class);
        String expectedUrl = "http://localhost:9001/application/oidc/logout"
                + "?id_token_hint=hint-value&client_id=identity-hub-portal&post_logout_redirect_uri=%2F&state=abc";
        when(loginClient.logoutRedirectUrl(InternalAppEnd.PORTAL, "IAS_portal-session"))
                .thenReturn(Optional.of(expectedUrl));
        PortalAuthController controller = new PortalAuthController(loginClient, mock(PortalAvatarService.class));

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/portal/v1/auth/logout");
        request.setCookies(new Cookie("ih_portal_session", "IAS_portal-session"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        ApiResult<PortalLogoutResp> result = controller.logout(request, response);

        assertThat(result.getData().redirectUri()).isEqualTo(expectedUrl);
        // 顺序不可反：先取地址（依赖会话内暂存的 hint），后撤销会话。
        InOrder order = inOrder(loginClient);
        order.verify(loginClient).logoutRedirectUrl(eq(InternalAppEnd.PORTAL), eq("IAS_portal-session"));
        order.verify(loginClient).revoke(InternalAppEnd.PORTAL, "IAS_portal-session");
        assertThat(response.getHeaders("Set-Cookie").stream()
                .anyMatch(header -> header.startsWith("ih_portal_session=")))
                .isTrue();
    }

    @Test
    void logoutWithoutAvailableUrlStillRevokesSession() {
        InternalAppLoginClient loginClient = mock(InternalAppLoginClient.class);
        when(loginClient.logoutRedirectUrl(InternalAppEnd.PORTAL, "IAS_portal-session"))
                .thenReturn(Optional.empty());
        PortalAuthController controller = new PortalAuthController(loginClient, mock(PortalAvatarService.class));

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/portal/v1/auth/logout");
        request.setCookies(new Cookie("ih_portal_session", "IAS_portal-session"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        ApiResult<PortalLogoutResp> result = controller.logout(request, response);

        assertThat(result.getData().redirectUri()).isNull();
        verify(loginClient).revoke(InternalAppEnd.PORTAL, "IAS_portal-session");
    }
}
