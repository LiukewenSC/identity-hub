package com.cu.identityhub.admin.user;

import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import com.cu.identityhub.kernel.login.store.LoginSessionStore;
import com.cu.identityhub.host.userdirectory.CreateUserCommand;
import com.cu.identityhub.host.userdirectory.DepartmentAssignment;
import com.cu.identityhub.host.userdirectory.UserDetail;
import com.cu.identityhub.host.userdirectory.UserDirectoryException;
import com.cu.identityhub.host.userdirectory.UserManagement;
import com.cu.identityhub.host.userdirectory.UserPage;
import com.cu.identityhub.host.userdirectory.UserQuery;
import com.cu.identityhub.host.userdirectory.UserSummary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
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
import com.cu.identityhub.host.userdirectory.UserErrors;

/**
 * 验证用户管理接口的参数、错误映射、密码不回声和状态变更会话失效。
 *
 * @author kewen
 * @since 2026-12-08
 */
class UserAdminControllerTest {

    private final UserManagement userManagement = mock(UserManagement.class);

    private final LoginSessionStore loginSessionStore = mock(LoginSessionStore.class);

    private final com.cu.identityhub.host.permission.RoleService roleService =
            mock(com.cu.identityhub.host.permission.RoleService.class);

    private final com.cu.identityhub.host.userdirectory.LoginFailureService loginFailureService =
            mock(com.cu.identityhub.host.userdirectory.LoginFailureService.class);

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        UserAdminService service = new UserAdminService(userManagement, loginSessionStore, roleService, loginFailureService,
                mock(com.cu.identityhub.host.file.FileStorageService.class));
        mvc = MockMvcBuilders.standaloneSetup(new UserAdminController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void listsUsersWithFilters() throws Exception {
        when(userManagement.listUsers(any())).thenReturn(new UserPage(List.of(summary()), 1, 1, 20));

        mvc.perform(get("/api/admin/v1/users")
                        .param("keyword", "admin")
                        .param("deptId", "10")
                        .param("includeDescendants", "true")
                        .param("primaryOnly", "true")
                        .param("page", "1")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].employeeNo").value("E0001"));

        ArgumentCaptor<UserQuery> query = ArgumentCaptor.forClass(UserQuery.class);
        verify(userManagement).listUsers(query.capture());
        assertThat(query.getValue().primaryOnly()).isTrue();
    }

    @Test
    void createsUserAndDoesNotEchoPassword() throws Exception {
        when(userManagement.createUser(any())).thenReturn(detail());

        String body = """
                {"employeeNo":"E0001","username":"admin","primaryDeptId":10,
                 "partTimeDeptIds":[11],"password":"secret"}
                """;
        mvc.perform(post("/api/admin/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employeeNo").value("E0001"))
                .andExpect(jsonPath("$.data.passwordConfigured").value(true))
                .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                        .doesNotContain("secret"));
    }

    @Test
    void rejectsMissingPrimaryDepartment() throws Exception {
        mvc.perform(post("/api/admin/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"employeeNo\":\"E0001\",\"username\":\"admin\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_PARAMS"));
    }

    @Test
    void mapsDuplicateUserConflict() throws Exception {
        when(userManagement.createUser(any())).thenThrow(new UserDirectoryException(
                UserErrors.USER_ALREADY_EXISTS, "employeeNo", "employeeNo already exists"));

        mvc.perform(post("/api/admin/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"employeeNo\":\"E0001\",\"username\":\"admin\",\"primaryDeptId\":10}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("USER_ALREADY_EXISTS"));
    }

    @Test
    void disablingUserDeletesSessions() throws Exception {
        when(userManagement.setEnabled(1L, false)).thenReturn(detail());

        mvc.perform(patch("/api/admin/v1/users/1/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(1));

        verify(loginSessionStore).revokeAllForUser(1L);
    }

    @Test
    void enablingUserKeepsSessions() throws Exception {
        when(userManagement.setEnabled(1L, true)).thenReturn(detail());

        mvc.perform(patch("/api/admin/v1/users/1/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isOk());

        verify(loginSessionStore, never()).revokeAllForUser(1L);
    }

    @Test
    void resetPasswordResponseDoesNotContainSecret() throws Exception {
        mvc.perform(put("/api/admin/v1/users/1/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"new-secret\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                        .doesNotContain("new-secret"));

        verify(userManagement).resetPassword(1L, "new-secret");
    }

    @Test
    void archivingLastPlatformAdminHolderIsRejected() throws Exception {
        when(roleService.isLastPlatformAdminHolder(30001L)).thenReturn(true);

        mvc.perform(patch("/api/admin/v1/users/30001/archived")
                        .contentType("application/json")
                        .content("{\"archived\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("LAST_PLATFORM_ADMIN_PROTECTED"));

        verify(userManagement, org.mockito.Mockito.never()).setArchived(30001L, true);
    }

    @Test
    void createsUserWithDictionaryAndReturnsDetailDicts() throws Exception {
        when(userManagement.createUser(any())).thenReturn(new UserDetail(1L, "E0001", "admin",
                "Administrator", "Admin", "Admin", "admin@example.com", "13800000001", 1,
                true, false, false, List.of(new DepartmentAssignment(10L, "D001", "研发部", true)),
                true, true, null, null, 1, 1, null, java.util.Map.of("employeeLevel", "P6")));

        mvc.perform(post("/api/admin/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeNo":"E0001","username":"admin","primaryDeptId":10,
                                 "partTimeDeptIds":[11],"dicts":{"employeeLevel":"P6"}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dicts.employeeLevel").value("P6"));

        ArgumentCaptor<CreateUserCommand> captor = ArgumentCaptor.forClass(CreateUserCommand.class);
        verify(userManagement).createUser(captor.capture());
        assertThat(captor.getValue().dicts()).containsEntry("employeeLevel", "P6");
    }

    @Test
    void userListSummaryDoesNotExposeDictionary() throws Exception {
        when(userManagement.listUsers(any())).thenReturn(new UserPage(List.of(summary()), 1, 1, 20));

        mvc.perform(get("/api/admin/v1/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].dicts").doesNotExist());
    }

    @Test
    void unlockAutoLockDelegatesToFailureServiceAndReturnsDetail() throws Exception {
        when(userManagement.getUser(1L)).thenReturn(detail());

        mvc.perform(patch("/api/admin/v1/users/1/auto-lock/unlock"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employeeNo").value("E0001"));

        verify(loginFailureService).unlock(1L);
        verify(loginSessionStore, never()).revokeAllForUser(1L);
    }

    private UserSummary summary() {
        return new UserSummary(1L, "E0001", "admin", "Administrator", "Admin", "Admin",
                "admin@example.com", "13800000001", 1, true, false, false,
                10L, "D001", "研发部", 0, null);
    }

    private UserDetail detail() {
        return new UserDetail(1L, "E0001", "admin", "Administrator", "Admin", "Admin",
                "admin@example.com", "13800000001", 1, true, false, false,
                List.of(new DepartmentAssignment(10L, "D001", "研发部", true)),
                true, true, null, null, 1, 1, null, java.util.Map.of());
    }
}
