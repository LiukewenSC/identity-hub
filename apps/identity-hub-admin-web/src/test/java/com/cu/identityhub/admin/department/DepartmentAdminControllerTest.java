package com.cu.identityhub.admin.department;

import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import com.cu.identityhub.host.userdirectory.DepartmentDetail;
import com.cu.identityhub.host.userdirectory.DepartmentNode;
import com.cu.identityhub.host.userdirectory.OrganizationManagement;
import com.cu.identityhub.host.userdirectory.UserDirectoryException;
import com.cu.identityhub.host.userdirectory.CreateDepartmentCommand;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.cu.identityhub.host.userdirectory.DepartmentErrors;

/**
 * 验证组织机构管理接口的树查询、创建、修改、归档和错误映射。
 *
 * @author kewen
 * @since 2026-12-08
 */
class DepartmentAdminControllerTest {

    private final OrganizationManagement organizationManagement = mock(OrganizationManagement.class);

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        DepartmentAdminService service = new DepartmentAdminService(organizationManagement);
        mvc = MockMvcBuilders.standaloneSetup(new DepartmentAdminController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void returnsDepartmentTree() throws Exception {
        when(organizationManagement.tree(false)).thenReturn(List.of(
                new DepartmentNode(0L, "ROOT", "根组织", 0L, 0, false, 3, 3, 3, List.of())));

        mvc.perform(get("/api/admin/v1/departments/tree"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].deptCode").value("ROOT"))
                .andExpect(jsonPath("$.data[0].id").value(0))
                .andExpect(jsonPath("$.data[0].primaryUserCount").value(3))
                .andExpect(jsonPath("$.data[0].subtreePrimaryUserCount").value(3))
                .andExpect(jsonPath("$.data[0].dicts").doesNotExist());
    }

    @Test
    void createsDepartmentWithDictionaryAndReturnsDetailDicts() throws Exception {
        when(organizationManagement.createDepartment(any())).thenReturn(new DepartmentDetail(
                1L, "D001", "研发部", 0L, 1, false, 0, 0, 0, 1, 1,
                java.util.Map.of("costCenter", "CC01")));

        mvc.perform(post("/api/admin/v1/departments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"deptCode":"D001","name":"研发部","parentId":0,"sortOrder":1,
                                 "dicts":{"costCenter":"CC01"}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dicts.costCenter").value("CC01"));

        ArgumentCaptor<CreateDepartmentCommand> captor = ArgumentCaptor.forClass(CreateDepartmentCommand.class);
        verify(organizationManagement).createDepartment(captor.capture());
        assertThat(captor.getValue().dicts()).containsEntry("costCenter", "CC01");
    }

    @Test
    void createsDepartment() throws Exception {
        when(organizationManagement.createDepartment(any())).thenReturn(detail());

        mvc.perform(post("/api/admin/v1/departments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deptCode\":\"D001\",\"name\":\"研发部\",\"parentId\":0,\"sortOrder\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deptCode").value("D001"));
    }

    @Test
    void mapsDuplicateDepartmentCode() throws Exception {
        when(organizationManagement.createDepartment(any())).thenThrow(new UserDirectoryException(
                DepartmentErrors.DEPARTMENT_ALREADY_EXISTS, "deptCode", "department code already exists"));

        mvc.perform(post("/api/admin/v1/departments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deptCode\":\"D001\",\"name\":\"研发部\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DEPARTMENT_ALREADY_EXISTS"));
    }

    @Test
    void mapsCycleOnMove() throws Exception {
        when(organizationManagement.updateDepartment(org.mockito.ArgumentMatchers.anyLong(), any()))
                .thenThrow(new UserDirectoryException(
                DepartmentErrors.DEPARTMENT_CYCLE, "parentId", "moving department would create a cycle"));

        mvc.perform(put("/api/admin/v1/departments/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"parentId\":2}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DEPARTMENT_CYCLE"));
    }

    @Test
    void archivesDepartment() throws Exception {
        when(organizationManagement.archiveDepartment(1L)).thenReturn(detail());

        mvc.perform(delete("/api/admin/v1/departments/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.archived").value(false));

        verify(organizationManagement).archiveDepartment(1L);
    }

    private DepartmentDetail detail() {
        return new DepartmentDetail(1L, "D001", "研发部", 0L, 1, false, 0, 0, 0, 1, 1, java.util.Map.of());
    }
}
