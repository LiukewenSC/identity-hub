package com.cu.identityhub.admin.application;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.application.AddApplicationAccessGrantCommand;
import com.cu.identityhub.host.application.ApplicationAccessGrantService;
import com.cu.identityhub.host.application.domain.ApplicationAccessGrantBo;
import com.cu.identityhub.host.application.domain.ApplicationAccessSubjectType;
import com.cu.identityhub.host.application.error.ApplicationInstanceErrors;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.permission.RoleService;
import com.cu.identityhub.host.permission.RoleView;
import com.cu.identityhub.host.userdirectory.OrganizationDirectory;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证应用准入维护接口的映射、展示名解析与域异常透传。
 *
 * @author kewen
 * @since 2026-12-11
 */
class ApplicationAccessAdminControllerTest {

    private final ApplicationAccessGrantService grantService = mock(ApplicationAccessGrantService.class);
    private final UserDirectory userDirectory = mock(UserDirectory.class);
    private final OrganizationDirectory organizationDirectory = mock(OrganizationDirectory.class);
    private final PermissionSystemService permissionSystemService = mock(PermissionSystemService.class);
    private final RoleService roleService = mock(RoleService.class);

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        ApplicationAccessAdminService service = new ApplicationAccessAdminService(
                grantService, userDirectory, organizationDirectory, permissionSystemService, roleService);
        mvc = MockMvcBuilders.standaloneSetup(new ApplicationAccessAdminController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        when(userDirectory.findByEmployeeNo("E0002")).thenReturn(Optional.of(
                new UserView(10L, "E0002", "user1", "User One", null, null, true, false, false, null)));
        when(permissionSystemService.list()).thenReturn(List.of(
                new PermissionSystemView(5L, "hr", "人力资源", null, false, true, 1, 1)));
        when(roleService.list(5L)).thenReturn(List.of(
                new RoleView(20L, 5L, "admin", "管理员", null, true, 1, 1)));
    }

    private ApplicationAccessGrantBo grant(long id, String subject) {
        ApplicationAccessGrantBo bo = new ApplicationAccessGrantBo();
        bo.setId(id);
        bo.setApplicationPluginInstanceId("corp-app");
        bo.setSubject(subject);
        return bo;
    }

    @Test
    void listsGrantsWithDisplayNames() throws Exception {
        when(grantService.list("corp-app")).thenReturn(List.of(grant(1L, "USER:E0002"), grant(2L, "ROLE:hr:admin")));

        mvc.perform(get("/api/admin/v1/application-plugin-instances/corp-app/access-grants"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].subjectType").value("USER"))
                .andExpect(jsonPath("$.data[0].displayName").value("User One"))
                .andExpect(jsonPath("$.data[1].subjectType").value("ROLE"))
                .andExpect(jsonPath("$.data[1].systemCode").value("hr"))
                .andExpect(jsonPath("$.data[1].displayName").value("管理员"));
    }

    @Test
    void addMapsStructuredSelectionToCommand() throws Exception {
        when(grantService.add(any(), any())).thenReturn(grant(3L, "USER:E0002"));

        mvc.perform(post("/api/admin/v1/application-plugin-instances/corp-app/access-grants")
                        .contentType("application/json")
                        .content("{\"subjectType\":\"USER\",\"userId\":\"10\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.subject").value("USER:E0002"));

        ArgumentCaptor<AddApplicationAccessGrantCommand> captor =
                ArgumentCaptor.forClass(AddApplicationAccessGrantCommand.class);
        verify(grantService).add(org.mockito.ArgumentMatchers.eq("corp-app"), captor.capture());
        assertThat(captor.getValue().subjectType()).isEqualTo(ApplicationAccessSubjectType.USER);
        assertThat(captor.getValue().userId()).isEqualTo(10L);
    }

    @Test
    void addPropagatesDomainRejection() throws Exception {
        when(grantService.add(any(), any())).thenThrow(new BusinessException(
                ApplicationInstanceErrors.APPLICATION_ACCESS_SUBJECT_UNAVAILABLE, "subject.role: SYSTEM_NOT_BOUND"));

        mvc.perform(post("/api/admin/v1/application-plugin-instances/corp-app/access-grants")
                        .contentType("application/json")
                        .content("{\"subjectType\":\"ROLE\",\"roleId\":\"20\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("APPLICATION_ACCESS_SUBJECT_UNAVAILABLE"));
    }

    @Test
    void deleteDelegatesToDomainService() throws Exception {
        mvc.perform(delete("/api/admin/v1/application-plugin-instances/corp-app/access-grants/3"))
                .andExpect(status().isOk());

        verify(grantService).delete("corp-app", 3L);
    }
}
