package com.cu.identityhub.admin.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cu.identityhub.admin.security.dto.AdminLogoutResp;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.permission.PermissionEvaluationService;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.kernel.internalclient.InternalAppEnd;
import com.cu.identityhub.kernel.internalclient.InternalAppLoginClient;
import jakarta.servlet.http.Cookie;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 验证管理端登出先生成标准 OP 登出地址再撤销管理端会话（不再直调宿主登录服务）。
 *
 * @author kewen
 * @since 2026-12-11
 */
class AdminAuthControllerLogoutTest {

    @Test
    void logoutReturnsStandardLogoutUrlAndRevokesAdminSessionAfterBuildingIt() {
        InternalAppLoginClient loginClient = mock(InternalAppLoginClient.class);
        String expectedUrl = "http://localhost:9001/application/oidc/logout"
                + "?id_token_hint=hint-value&client_id=identity-hub-admin&post_logout_redirect_uri=%2F&state=abc";
        when(loginClient.logoutRedirectUrl(InternalAppEnd.ADMIN, "IAS_admin-session"))
                .thenReturn(Optional.of(expectedUrl));
        AdminAuthController controller = new AdminAuthController(loginClient,
                mock(PermissionSystemService.class), mock(PermissionEvaluationService.class));

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/admin/v1/auth/logout");
        request.setCookies(new Cookie("ih_admin_session", "IAS_admin-session"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        ApiResult<AdminLogoutResp> result = controller.logout(request, response);

        assertThat(result.getData().redirectUri()).isEqualTo(expectedUrl);
        // 顺序不可反：先取地址（依赖会话内暂存的 hint），后撤销会话。
        InOrder order = inOrder(loginClient);
        order.verify(loginClient).logoutRedirectUrl(eq(InternalAppEnd.ADMIN), eq("IAS_admin-session"));
        order.verify(loginClient).revoke(InternalAppEnd.ADMIN, "IAS_admin-session");
        assertThat(response.getHeaders("Set-Cookie").stream()
                .anyMatch(header -> header.startsWith("ih_admin_session=")))
                .isTrue();
    }

    @Test
    void logoutWithoutAvailableUrlStillRevokesSession() {
        InternalAppLoginClient loginClient = mock(InternalAppLoginClient.class);
        when(loginClient.logoutRedirectUrl(InternalAppEnd.ADMIN, "IAS_admin-session"))
                .thenReturn(Optional.empty());
        AdminAuthController controller = new AdminAuthController(loginClient,
                mock(PermissionSystemService.class), mock(PermissionEvaluationService.class));

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/admin/v1/auth/logout");
        request.setCookies(new Cookie("ih_admin_session", "IAS_admin-session"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        ApiResult<AdminLogoutResp> result = controller.logout(request, response);

        assertThat(result.getData().redirectUri()).isNull();
        verify(loginClient).revoke(InternalAppEnd.ADMIN, "IAS_admin-session");
    }
}
