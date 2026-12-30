package com.cu.identityhub.admin.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cu.identityhub.admin.application.ApplicationAccessAdminController;
import com.cu.identityhub.admin.application.ApplicationAccessAdminService;
import com.cu.identityhub.admin.application.ApplicationPluginInstanceAdminController;
import com.cu.identityhub.admin.application.ApplicationPluginInstanceAdminService;
import com.cu.identityhub.admin.permission.PermissionSystemAdminController;
import com.cu.identityhub.admin.user.UserAdminController;
import com.cu.identityhub.admin.user.UserAdminService;
import com.cu.identityhub.admin.permission.PermissionSystemAdminService;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.permission.FunctionService;
import com.cu.identityhub.host.permission.GrantService;
import com.cu.identityhub.host.permission.MenuService;
import com.cu.identityhub.host.permission.PermissionEvaluationService;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.permission.RoleService;
import com.cu.identityhub.host.permission.RoleView;
import com.cu.identityhub.host.userdirectory.UserDetail;
import com.cu.identityhub.host.userdirectory.UserManagement;
import com.cu.identityhub.kernel.internalclient.InternalAppLoginClient;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 验证功能判定拦截器：授权放行、无授权 403、未标注失败关闭、会话端点白名单、内置目标写保护与系统应用切换。
 *
 * @author kewen
 * @since 2026-12-15
 */
class AdminFunctionInterceptorTest {

    private PermissionSystemAdminService systemAdminService;
    private RoleService roleService;
    private ApplicationAccessAdminService accessAdminService;
    private UserAdminService userAdminService;
    private ApplicationPluginInstanceAdminService applicationAdminService;
    private UserManagement userManagement;
    private PermissionEvaluationService evaluation;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        PermissionSystemService systemService = mock(PermissionSystemService.class);
        when(systemService.findBuiltin()).thenReturn(
                new PermissionSystemView(10001L, "identity-hub", "内置权限系统", null, true, true, 1, 1));
        evaluation = mock(PermissionEvaluationService.class);
        systemAdminService = mock(PermissionSystemAdminService.class);
        roleService = mock(RoleService.class);
        accessAdminService = mock(ApplicationAccessAdminService.class);
        userAdminService = mock(UserAdminService.class);
        userManagement = mock(UserManagement.class);
        applicationAdminService = mock(ApplicationPluginInstanceAdminService.class);
        PermissionSystemAdminController permissionController = new PermissionSystemAdminController(
                systemAdminService, roleService, mock(FunctionService.class), mock(GrantService.class),
                mock(MenuService.class), evaluation);
        AdminAuthController authController = new AdminAuthController(mock(InternalAppLoginClient.class),
                systemService, evaluation);
        mvc = MockMvcBuilders.standaloneSetup(permissionController, authController,
                        new ApplicationAccessAdminController(accessAdminService),
                        new UserAdminController(userAdminService),
                        new ApplicationPluginInstanceAdminController(applicationAdminService),
                        new UnmappedController())
                // 按生产装配加入请求体缓存过滤器：拦截器预读 PUT JSON 体后控制器仍可重复读。
                .addFilters(new com.cu.identityhub.kernel.web.filter.CachedBodyFilter())
                .setControllerAdvice(new GlobalExceptionHandler())
                .addInterceptors(new AdminFunctionInterceptor(systemService, evaluation,
                        userManagement, new tools.jackson.databind.ObjectMapper()))
                .build();
    }

    @Test
    void allowsWhenOperationGranted() throws Exception {
        when(evaluation.hasOperationByUserId(10001L, 10L, "authz-permission-system", "read")).thenReturn(true);
        when(systemAdminService.list()).thenReturn(List.of());

        mvc.perform(get("/api/admin/v1/permission-systems").requestAttr(
                        AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isOk());
    }

    @Test
    void deniesWhenOperationMissing() throws Exception {
        when(evaluation.hasOperationByUserId(10001L, 10L, "authz-permission-system", "read")).thenReturn(false);

        mvc.perform(get("/api/admin/v1/permission-systems").requestAttr(
                        AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ADMIN_FUNCTION_FORBIDDEN"));
        verify(systemAdminService, never()).list();
    }

    @Test
    void deniesUnannotatedEndpoint() throws Exception {
        mvc.perform(get("/api/admin/v1/test-unmapped").requestAttr(
                        AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ADMIN_FUNCTION_FORBIDDEN"));
    }

    @Test
    void whitelistsMeEndpointWithoutFunctionGrant() throws Exception {
        mvc.perform(get("/api/admin/v1/auth/me").requestAttr(
                        AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sub").value("E0001"));
    }

    @Test
    void blocksBuiltinTargetWriteForPermissionAdmin() throws Exception {
        when(evaluation.hasOperationByUserId(10001L, 10L, "authz-role", "create")).thenReturn(true);
        when(evaluation.listSubjectsByUserId(10001L, 10L)).thenReturn(List.of("ROLE:identity-hub:permission-admin"));

        mvc.perform(post("/api/admin/v1/permission-systems/10001/roles")
                        .contentType("application/json").content("{\"code\":\"x\",\"name\":\"X\"}")
                        .requestAttr(AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isForbidden());
        verify(roleService, never()).create(eq(10001L), any());
    }

    @Test
    void allowsBuiltinTargetWriteForPlatformAdmin() throws Exception {
        when(evaluation.hasOperationByUserId(10001L, 10L, "authz-role", "create")).thenReturn(true);
        when(evaluation.listSubjectsByUserId(10001L, 10L)).thenReturn(List.of("ROLE:identity-hub:platform-admin"));
        when(roleService.create(eq(10001L), any()))
                .thenReturn(new RoleView(30L, 10001L, "x", "X", null, true, 1, 1));

        mvc.perform(post("/api/admin/v1/permission-systems/10001/roles")
                        .contentType("application/json").content("{\"code\":\"x\",\"name\":\"X\"}")
                        .requestAttr(AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("x"));
    }

    @Test
    void allowsBuiltinTargetReadForPermissionAdmin() throws Exception {
        when(evaluation.hasOperationByUserId(10001L, 10L, "authz-role", "read")).thenReturn(true);
        when(roleService.list(10001L)).thenReturn(List.of());

        mvc.perform(get("/api/admin/v1/permission-systems/10001/roles").requestAttr(
                        AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isOk());
    }

    @Test
    void switchesToSystemAccessFunctionForSystemApplication() throws Exception {
        when(evaluation.hasOperationByUserId(10001L, 10L, "system-application-access", "read")).thenReturn(true);
        when(accessAdminService.list("identity-hub-admin")).thenReturn(List.of());

        mvc.perform(get("/api/admin/v1/application-plugin-instances/identity-hub-admin/access-grants")
                        .requestAttr(AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isOk());
    }

    @Test
    void usesDeclaredAccessFunctionForOrdinaryApplication() throws Exception {
        when(evaluation.hasOperationByUserId(10001L, 10L, "application-access", "read")).thenReturn(true);
        when(accessAdminService.list("ordinary-app")).thenReturn(List.of());

        mvc.perform(get("/api/admin/v1/application-plugin-instances/ordinary-app/access-grants")
                        .requestAttr(AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isOk());
    }

    @Test
    void blocksNonHolderResettingPlatformHolderPassword() throws Exception {
        when(evaluation.hasOperationByUserId(10001L, 10L, "user", "reset-password")).thenReturn(true);
        when(evaluation.listSubjectsByUserId(10001L, 10L)).thenReturn(List.of("USER:E0001"));
        when(evaluation.listSubjectsByUserId(10001L, 20L))
                .thenReturn(List.of("USER:E0002", "ROLE:identity-hub:platform-admin"));

        mvc.perform(put("/api/admin/v1/users/20/password")
                        .contentType("application/json").content("{\"password\":\"NewPass123\"}")
                        .requestAttr(AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ADMIN_FUNCTION_FORBIDDEN"));
        verify(userAdminService, never()).resetPassword(eq(20L), any());
    }

    @Test
    void blocksNonHolderTogglingPlatformHolderCredential() throws Exception {
        when(evaluation.hasOperationByUserId(10001L, 10L, "user", "credential-enable")).thenReturn(true);
        when(evaluation.listSubjectsByUserId(10001L, 10L)).thenReturn(List.of("USER:E0001"));
        when(evaluation.listSubjectsByUserId(10001L, 20L))
                .thenReturn(List.of("USER:E0002", "ROLE:identity-hub:platform-admin"));

        mvc.perform(patch("/api/admin/v1/users/20/credential-enabled")
                        .contentType("application/json").content("{\"enabled\":false}")
                        .requestAttr(AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isForbidden());
        verify(userAdminService, never()).setCredentialEnabled(eq(20L), any());
    }

    @Test
    void allowsNonHolderResettingOrdinaryUserPassword() throws Exception {
        when(evaluation.hasOperationByUserId(10001L, 10L, "user", "reset-password")).thenReturn(true);
        when(evaluation.listSubjectsByUserId(10001L, 10L)).thenReturn(List.of("USER:E0001"));
        when(evaluation.listSubjectsByUserId(10001L, 20L)).thenReturn(List.of("USER:E0002"));

        mvc.perform(put("/api/admin/v1/users/20/password")
                        .contentType("application/json").content("{\"password\":\"NewPass123\"}")
                        .requestAttr(AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isOk());
        verify(userAdminService).resetPassword(20L, "NewPass123");
    }

    @Test
    void allowsPlatformHolderResettingPlatformHolderPassword() throws Exception {
        when(evaluation.hasOperationByUserId(10001L, 10L, "user", "reset-password")).thenReturn(true);
        when(evaluation.listSubjectsByUserId(10001L, 10L))
                .thenReturn(List.of("USER:E0001", "ROLE:identity-hub:platform-admin"));
        when(evaluation.listSubjectsByUserId(10001L, 20L))
                .thenReturn(List.of("USER:E0002", "ROLE:identity-hub:platform-admin"));

        mvc.perform(put("/api/admin/v1/users/20/password")
                        .contentType("application/json").content("{\"password\":\"NewPass123\"}")
                        .requestAttr(AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isOk());
        verify(userAdminService).resetPassword(20L, "NewPass123");
    }

    @Test
    void blocksNonHolderChangingPlatformHolderEmail() throws Exception {
        stubHolderUpdate(false, true);
        when(userManagement.getUser(20L)).thenReturn(holderDetail());

        mvc.perform(put("/api/admin/v1/users/20")
                        .contentType("application/json")
                        .content("{\"username\":\"holder\",\"email\":\"attacker@example.com\","
                                + "\"phone\":\"13800000020\",\"primaryDeptId\":100}")
                        .requestAttr(AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ADMIN_FUNCTION_FORBIDDEN"));
        verify(userAdminService, never()).update(eq(20L), any());
    }

    @Test
    void blocksNonHolderChangingPlatformHolderPhone() throws Exception {
        stubHolderUpdate(false, true);
        when(userManagement.getUser(20L)).thenReturn(holderDetail());

        // 手机号是短信找回通道，改绑到操作者号码与改邮箱同构，同样必须拦截。
        mvc.perform(put("/api/admin/v1/users/20")
                        .contentType("application/json")
                        .content("{\"username\":\"holder\",\"email\":\"holder@example.com\","
                                + "\"phone\":\"13999999999\",\"primaryDeptId\":100}")
                        .requestAttr(AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ADMIN_FUNCTION_FORBIDDEN"));
        verify(userAdminService, never()).update(eq(20L), any());
    }

    @Test
    void blocksNonHolderChangingPlatformHolderUsername() throws Exception {
        stubHolderUpdate(false, true);
        when(userManagement.getUser(20L)).thenReturn(holderDetail());

        mvc.perform(put("/api/admin/v1/users/20")
                        .contentType("application/json")
                        .content("{\"username\":\"renamed\",\"email\":\"holder@example.com\","
                                + "\"phone\":\"13800000020\",\"primaryDeptId\":100}")
                        .requestAttr(AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isForbidden());
        verify(userAdminService, never()).update(eq(20L), any());
    }

    @Test
    void allowsNonHolderUpdatingPlatformHolderWithUnchangedLoginIdentifiers() throws Exception {
        stubHolderUpdate(false, true);
        when(userManagement.getUser(20L)).thenReturn(holderDetail());

        // 全量回填但登录标识与现值完全一致（仅改普通资料）不算变更，不误拦。
        mvc.perform(put("/api/admin/v1/users/20")
                        .contentType("application/json")
                        .content("{\"username\":\"holder\",\"name\":\"New Name\","
                                + "\"email\":\"holder@example.com\",\"phone\":\"13800000020\","
                                + "\"primaryDeptId\":100}")
                        .requestAttr(AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isOk());
        verify(userAdminService).update(eq(20L), any());
    }

    @Test
    void allowsNonHolderUpdatingOrdinaryUserEmail() throws Exception {
        stubHolderUpdate(false, false);

        mvc.perform(put("/api/admin/v1/users/20")
                        .contentType("application/json")
                        .content("{\"username\":\"someone\",\"email\":\"new@example.com\","
                                + "\"phone\":\"13800000020\",\"primaryDeptId\":100}")
                        .requestAttr(AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isOk());
        verify(userAdminService).update(eq(20L), any());
    }

    @Test
    void allowsPlatformHolderChangingOwnEmail() throws Exception {
        stubHolderUpdate(true, true);
        when(userManagement.getUser(20L)).thenReturn(holderDetail());

        mvc.perform(put("/api/admin/v1/users/20")
                        .contentType("application/json")
                        .content("{\"username\":\"holder\",\"email\":\"mine@example.com\","
                                + "\"phone\":\"13800000020\",\"primaryDeptId\":100}")
                        .requestAttr(AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isOk());
        verify(userAdminService).update(eq(20L), any());
    }

    /** 桩：操作者（10）与目标（20）的 user.update 授权及持有者主体。 */
    private void stubHolderUpdate(boolean operatorHolder, boolean targetHolder) {
        when(evaluation.hasOperationByUserId(10001L, 10L, "user", "update")).thenReturn(true);
        when(evaluation.listSubjectsByUserId(10001L, 10L)).thenReturn(operatorHolder
                ? List.of("USER:E0001", "ROLE:identity-hub:platform-admin")
                : List.of("USER:E0001"));
        when(evaluation.listSubjectsByUserId(10001L, 20L)).thenReturn(targetHolder
                ? List.of("USER:E0002", "ROLE:identity-hub:platform-admin")
                : List.of("USER:E0002"));
    }

    /** 构造目标持有者的详情读模型（登录标识取固定现值供变更比对）。 */
    private UserDetail holderDetail() {
        return new UserDetail(20L, "E0002", "holder", "Holder", null, null,
                "holder@example.com", "13800000020", null, true, false, false,
                List.of(), true, true, null, null, 0L, 0L, null, java.util.Map.of());
    }

    @Test
    void requiresSystemAccessFunctionForSystemInstanceDetail() throws Exception {
        when(evaluation.hasOperationByUserId(10001L, 10L, "application-instance", "read")).thenReturn(true);
        when(evaluation.hasOperationByUserId(10001L, 10L, "system-application-access", "read")).thenReturn(false);

        mvc.perform(get("/api/admin/v1/application-plugin-instances/identity-hub-admin")
                        .requestAttr(AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isForbidden());
        verify(applicationAdminService, never()).getInstance(any());
    }

    @Test
    void allowsOrdinaryInstanceDetailWithApplicationInstanceRead() throws Exception {
        when(evaluation.hasOperationByUserId(10001L, 10L, "application-instance", "read")).thenReturn(true);

        mvc.perform(get("/api/admin/v1/application-plugin-instances/ordinary-app")
                        .requestAttr(AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isOk());
        verify(applicationAdminService).getInstance("ordinary-app");
    }

    @Test
    void usesDeclaredFunctionForSystemInstanceUpdate() throws Exception {
        when(evaluation.hasOperationByUserId(10001L, 10L, "application-instance", "update")).thenReturn(true);

        mvc.perform(put("/api/admin/v1/application-plugin-instances/identity-hub-admin")
                        .contentType("application/json").content("{}")
                        .requestAttr(AdminSessionFilter.SESSION_ATTRIBUTE, session(10L)))
                .andExpect(status().isOk());
        verify(applicationAdminService).update(eq("identity-hub-admin"), any());
    }

    private InternalAppSession session(long userId) {
        InternalAppSession session = new InternalAppSession();
        session.setUserId(userId);
        session.setSub("E0001");
        session.setName("Tester");
        return session;
    }

    /** 未标注的测试控制器：验证失败关闭。 */
    @RestController
    static class UnmappedController {

        /** 测试端点（故意无功能标注）。 */
        @GetMapping("/api/admin/v1/test-unmapped")
        public ApiResult<Void> unmapped() {
            return ApiResult.ok();
        }
    }
}
