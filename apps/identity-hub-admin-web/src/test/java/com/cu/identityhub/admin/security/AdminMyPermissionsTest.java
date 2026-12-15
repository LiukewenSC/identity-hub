package com.cu.identityhub.admin.security;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cu.identityhub.host.permission.AllowedOperation;
import com.cu.identityhub.host.permission.MenuNode;
import com.cu.identityhub.host.permission.PermissionEvaluationService;
import com.cu.identityhub.host.permission.PermissionPreview;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.kernel.internalclient.InternalAppLoginClient;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * 验证当前用户权限端点：有授权返回操作集与菜单树，无授权返回空集而非拒绝。
 *
 * @author kewen
 * @since 2026-12-15
 */
class AdminMyPermissionsTest {

    private PermissionSystemService systemService;
    private PermissionEvaluationService evaluation;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        systemService = mock(PermissionSystemService.class);
        evaluation = mock(PermissionEvaluationService.class);
        AdminAuthController controller = new AdminAuthController(mock(InternalAppLoginClient.class),
                systemService, evaluation);
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        when(systemService.findBuiltin()).thenReturn(
                new PermissionSystemView(10001L, "identity-hub", "内置权限系统", null, true, true, 1, 1));
    }

    @Test
    void returnsOperationsAndMenuTreeForAuthorizedUser() throws Exception {
        MenuNode child = new MenuNode(10007L, 10001L, 10001L, "accounts-org-users", "组织与人员", "MENU",
                "/accounts/org-users", null, null, null, 1, false, null, 10001L, "read", null, false, 1, 1,
                List.of());
        MenuNode root = new MenuNode(10001L, 10001L, 0L, "accounts", "账号管理", "DIRECTORY",
                null, null, null, "User", 1, false, null, null, null, null, false, 1, 1, List.of(child));
        when(evaluation.previewByUserId(10001L, 10001L)).thenReturn(new PermissionPreview(10001L, "E0001",
                List.of("ROLE:identity-hub:platform-admin"),
                List.of(new AllowedOperation("user", "read"), new AllowedOperation("signing-key", "rotate")),
                List.of(root)));

        mvc.perform(get("/api/admin/v1/auth/my-permissions")
                        .requestAttr(AdminSessionFilter.SESSION_ATTRIBUTE, session(10001L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.operations[0].functionCode").value("user"))
                .andExpect(jsonPath("$.data.operations[1].functionCode").value("signing-key"))
                .andExpect(jsonPath("$.data.menus[0].code").value("accounts"))
                .andExpect(jsonPath("$.data.menus[0].children[0].code").value("accounts-org-users"));
    }

    @Test
    void returnsEmptyPermissionsForUserWithoutGrants() throws Exception {
        when(evaluation.previewByUserId(10001L, 20002L)).thenReturn(new PermissionPreview(10001L, "E0002",
                List.of(), List.of(), List.of()));

        mvc.perform(get("/api/admin/v1/auth/my-permissions")
                        .requestAttr(AdminSessionFilter.SESSION_ATTRIBUTE, session(20002L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.operations").isEmpty())
                .andExpect(jsonPath("$.data.menus").isEmpty());
    }

    private InternalAppSession session(long userId) {
        InternalAppSession session = new InternalAppSession();
        session.setUserId(userId);
        session.setSub("E0001");
        return session;
    }
}
