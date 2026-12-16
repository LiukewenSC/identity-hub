package com.cu.identityhub.admin.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cu.identityhub.admin.department.DepartmentAdminService;
import com.cu.identityhub.admin.department.dto.DepartmentSummaryResp;
import com.cu.identityhub.admin.permission.PermissionSelectionController;
import com.cu.identityhub.admin.security.AdminFunctionInterceptor;
import com.cu.identityhub.admin.security.AdminSessionFilter;
import com.cu.identityhub.admin.user.UserAdminController;
import com.cu.identityhub.admin.user.UserAdminService;
import com.cu.identityhub.admin.user.dto.UserPageResp;
import com.cu.identityhub.admin.user.dto.UserSummaryResp;
import com.cu.identityhub.host.permission.PermissionEvaluationService;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSystemErrors;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * 验证选择器接口的最小投影字段与按消费方功能判定的准入对照。
 *
 * @author kewen
 * @since 2026-12-15
 */
class SelectionOptionsApiTest {

    @Test
    void userOptionProjectionExcludesContactFields() {
        UserAdminService userService = mock(UserAdminService.class);
        when(userService.list(any())).thenReturn(new UserPageResp(List.of(userSummary()), 1, 1, 200));
        PermissionSelectionController controller = new PermissionSelectionController(
                selectionService(userService, mock(DepartmentAdminService.class),
                        mock(ApplicationPluginInstanceAdminService.class)),
                mock(PermissionSystemService.class));

        var result = controller.userOptions(10001L, null, 200).getData();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).employeeNo()).isEqualTo("E0001");
        assertThat(directoryFieldNames(result.get(0)))
                .containsExactly("id", "employeeNo", "username", "name", "displayName");
    }

    @Test
    void departmentOptionsFilterByKeywordAndProjectMinimally() {
        DepartmentAdminService deptService = mock(DepartmentAdminService.class);
        when(deptService.list(false)).thenReturn(List.of(
                new DepartmentSummaryResp(1L, "D001", "研发部", 0L, 1, false, 3, 2, 2),
                new DepartmentSummaryResp(2L, "D002", "市场部", 0L, 2, false, 1, 1, 1)));
        ApplicationAccessSelectionController controller = new ApplicationAccessSelectionController(
                selectionService(mock(UserAdminService.class), deptService,
                        mock(ApplicationPluginInstanceAdminService.class)));

        var result = controller.departmentOptions("研发", false).getData();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).deptCode()).isEqualTo("D001");
        assertThat(directoryFieldNames(result.get(0))).containsExactly("id", "deptCode", "name");
    }

    @Test
    void accessHolderCanUseOptionsButNotFullUserList() throws Exception {
        UserAdminService userService = mock(UserAdminService.class);
        when(userService.list(any())).thenReturn(new UserPageResp(List.of(userSummary()), 1, 1, 200));
        PermissionSystemService systemService = mock(PermissionSystemService.class);
        when(systemService.findBuiltin()).thenReturn(
                new PermissionSystemView(10001L, "identity-hub", "内置权限系统", null, true, true, 1, 1));
        PermissionEvaluationService evaluation = mock(PermissionEvaluationService.class);
        when(evaluation.hasOperationByUserId(10001L, 10L, "application-access", "read")).thenReturn(true);
        when(evaluation.hasOperationByUserId(10001L, 10L, "user", "read")).thenReturn(false);
        InternalAppSession session = new InternalAppSession();
        session.setUserId(10L);
        session.setSub("E0001");

        MockMvc mvc = MockMvcBuilders.standaloneSetup(
                        new ApplicationAccessSelectionController(
                                selectionService(userService, mock(DepartmentAdminService.class),
                                        mock(ApplicationPluginInstanceAdminService.class))),
                        new UserAdminController(userService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addInterceptors(new AdminFunctionInterceptor(systemService, evaluation,
                        mock(com.cu.identityhub.host.userdirectory.UserManagement.class),
                        new tools.jackson.databind.ObjectMapper()))
                .build();

        mvc.perform(get("/api/admin/v1/application-access/user-options")
                        .requestAttr(AdminSessionFilter.SESSION_ATTRIBUTE, session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].employeeNo").value("E0001"))
                .andExpect(jsonPath("$.data[0].email").doesNotExist())
                .andExpect(jsonPath("$.data[0].phone").doesNotExist());
        mvc.perform(get("/api/admin/v1/users")
                        .requestAttr(AdminSessionFilter.SESSION_ATTRIBUTE, session))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsUnknownSystemIdBeforeListingOptions() {
        UserAdminService userService = mock(UserAdminService.class);
        PermissionSystemService systemService = mock(PermissionSystemService.class);
        when(systemService.get(999L)).thenThrow(new PermissionException(
                PermissionSystemErrors.PERMISSION_SYSTEM_NOT_FOUND, "systemId", "systemId: NOT_FOUND"));
        PermissionSelectionController controller = new PermissionSelectionController(
                selectionService(userService, mock(DepartmentAdminService.class),
                        mock(ApplicationPluginInstanceAdminService.class)),
                systemService);

        assertThatThrownBy(() -> controller.userOptions(999L, null, 200))
                .isInstanceOf(PermissionException.class);
        verify(userService, never()).list(any());
    }

    private SelectionOptionsAdminService selectionService(UserAdminService userService,
                                                          DepartmentAdminService deptService,
                                                          ApplicationPluginInstanceAdminService appService) {
        return new SelectionOptionsAdminService(userService, deptService, appService);
    }

    private UserSummaryResp userSummary() {
        return new UserSummaryResp(10001L, "E0001", "admin", "管理员", "Admin", "Admin",
                "admin@example.com", "13800000001", 1, true, false, false, 0L, "ROOT", "根组织", 0, null);
    }

    private List<String> directoryFieldNames(Object record) {
        return Arrays.stream(record.getClass().getRecordComponents())
                .map(RecordComponent::getName).toList();
    }
}
