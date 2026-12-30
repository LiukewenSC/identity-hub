package com.cu.identityhub.admin.permission;

import com.cu.identityhub.host.permission.AllowedOperation;
import com.cu.identityhub.host.permission.CreateRoleCommand;
import com.cu.identityhub.host.permission.FunctionService;
import com.cu.identityhub.host.permission.GrantService;
import com.cu.identityhub.host.permission.MenuService;
import com.cu.identityhub.host.permission.PermissionEvaluationService;
import com.cu.identityhub.host.permission.PermissionPreview;
import com.cu.identityhub.host.permission.RoleDetailView;
import com.cu.identityhub.host.permission.RoleService;
import com.cu.identityhub.host.permission.RoleView;
import com.cu.identityhub.admin.permission.dto.PermissionSystemResp;
import com.cu.identityhub.admin.security.AdminSessionFilter;
import com.cu.identityhub.kernel.internalclient.InternalAppEnd;
import com.cu.identityhub.kernel.internalclient.InternalAppLoginClient;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import jakarta.servlet.http.Cookie;
import java.util.Optional;
import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import com.cu.identityhub.kernel.web.filter.FilterTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证权限系统管理接口的路由、请求校验、预览响应和管理登录会话保护。
 *
 * @author kewen
 * @since 2026-12-10
 */
class PermissionSystemAdminControllerTest {

    private PermissionSystemAdminService systemService;
    private RoleService roleService;
    private FunctionService functionService;
    private GrantService grantService;
    private MenuService menuService;
    private PermissionEvaluationService evaluation;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        systemService = mock(PermissionSystemAdminService.class);
        roleService = mock(RoleService.class);
        functionService = mock(FunctionService.class);
        grantService = mock(GrantService.class);
        menuService = mock(MenuService.class);
        evaluation = mock(PermissionEvaluationService.class);
        PermissionSystemAdminController controller = new PermissionSystemAdminController(
                systemService, roleService, functionService, grantService, menuService, evaluation);
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void listsPermissionSystems() throws Exception {
        when(systemService.list()).thenReturn(List.of(
                new PermissionSystemResp(1L, "hr", "人力资源", null, false, true, 1, 1)));

        mvc.perform(get("/api/admin/v1/permission-systems"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].code").value("hr"))
                .andExpect(jsonPath("$.data[0].enabled").value(true));
    }

    @Test
    void createsPermissionSystemFromCommandBody() throws Exception {
        when(systemService.create(any())).thenReturn(
                new PermissionSystemResp(2L, "crm", "客户", null, false, true, 1, 1));

        mvc.perform(post("/api/admin/v1/permission-systems")
                        .contentType("application/json")
                        .content("{\"code\":\"crm\",\"name\":\"客户\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("crm"));
    }

    @Test
    void requiresEnabledFlag() throws Exception {
        mvc.perform(patch("/api/admin/v1/permission-systems/1/enabled")
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_FIELD"));
    }

    @Test
    void returnsPreviewOperationsAndMenus() throws Exception {
        when(evaluation.preview(1L, "E0001")).thenReturn(new PermissionPreview(
                1L, "E0001", List.of("ROLE:hr:admin"),
                List.of(new AllowedOperation("user", "read")), List.of()));

        mvc.perform(get("/api/admin/v1/permission-systems/1/preview").param("employeeNo", "E0001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employeeNo").value("E0001"))
                .andExpect(jsonPath("$.data.operations[0].functionCode").value("user"))
                .andExpect(jsonPath("$.data.operations[0].operationCode").value("read"));
    }

    @Test
    void userRoleReplacementAcceptsStringIds() throws Exception {
        when(roleService.replaceUserRoles(eq(1L), eq(10L), any())).thenReturn(List.of(
                new RoleView(20L, 1L, "admin", "管理员", null, true, 1, 1)));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/admin/v1/permission-systems/1/users/10/roles")
                        .contentType("application/json")
                        .content("{\"roleIds\":[\"20\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].code").value("admin"));
    }

    @Test
    void createsRoleWithDictionaryAndReturnsRoleDetailDictionary() throws Exception {
        when(roleService.create(eq(1L), any())).thenReturn(
                new RoleView(20L, 1L, "admin", "管理员", null, true, 1, 1));

        mvc.perform(post("/api/admin/v1/permission-systems/1/roles")
                        .contentType("application/json")
                        .content("""
                                {"code":"admin","name":"管理员","dicts":{"title":"主管"}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("admin"))
                .andExpect(jsonPath("$.data.dicts").doesNotExist());

        ArgumentCaptor<CreateRoleCommand> command = ArgumentCaptor.forClass(CreateRoleCommand.class);
        verify(roleService).create(eq(1L), command.capture());
        assertThat(command.getValue().dicts()).containsEntry("title", "主管");

        when(roleService.getDetail(1L, 20L)).thenReturn(new RoleDetailView(
                20L, 1L, "admin", "管理员", null, true, 1, 1, Map.of("title", "主管")));
        when(roleService.list(1L)).thenReturn(List.of(
                new RoleView(20L, 1L, "admin", "管理员", null, true, 1, 1)));

        mvc.perform(get("/api/admin/v1/permission-systems/1/roles/20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("admin"))
                .andExpect(jsonPath("$.data.dicts.title").value("主管"));

        mvc.perform(get("/api/admin/v1/permission-systems/1/roles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].dicts").doesNotExist());
    }

    @Test
    void permissionEndpointsRequireAdminSession() throws Exception {
        InternalAppLoginClient loginClient = mock(InternalAppLoginClient.class);
        InternalAppSession session = new InternalAppSession();
        session.setSub("E0001");
        when(loginClient.validateSession(eq(InternalAppEnd.ADMIN), anyString()))
                .thenAnswer(invocation -> "good-session".equals(invocation.getArgument(1))
                        ? Optional.of(session)
                        : Optional.empty());
        MockMvc protectedMvc = MockMvcBuilders.standaloneSetup(
                        new PermissionSystemAdminController(systemService, roleService, functionService,
                                grantService, menuService, evaluation))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(FilterTestSupport.bridge(), new AdminSessionFilter(loginClient))
                .build();

        protectedMvc.perform(get("/api/admin/v1/permission-systems"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ADMIN_SESSION_REQUIRED"));

        protectedMvc.perform(get("/api/admin/v1/permission-systems")
                        .cookie(new Cookie("ih_admin_session", "good-session")))
                .andExpect(status().isOk());
    }
}
