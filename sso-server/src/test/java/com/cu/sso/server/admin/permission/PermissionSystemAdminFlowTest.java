package com.cu.sso.server.admin.permission;

import com.cu.sso.permission.FunctionService;
import com.cu.sso.permission.GrantService;
import com.cu.sso.permission.MenuService;
import com.cu.sso.permission.OperationCatalogCodec;
import com.cu.sso.permission.PermissionEvaluationService;
import com.cu.sso.permission.PermissionSystemService;
import com.cu.sso.permission.RoleService;
import com.cu.sso.permission.internal.DefaultFunctionService;
import com.cu.sso.permission.internal.DefaultGrantService;
import com.cu.sso.permission.internal.DefaultMenuService;
import com.cu.sso.permission.internal.DefaultPermissionEvaluationService;
import com.cu.sso.permission.internal.DefaultPermissionSystemService;
import com.cu.sso.permission.internal.DefaultRoleService;
import com.cu.sso.permission.internal.mapper.AuthzFunctionGrantMapper;
import com.cu.sso.permission.internal.mapper.AuthzFunctionMapper;
import com.cu.sso.permission.internal.mapper.AuthzMenuMapper;
import com.cu.sso.permission.internal.mapper.AuthzPermissionSystemMapper;
import com.cu.sso.permission.internal.mapper.AuthzRoleMapper;
import com.cu.sso.permission.internal.mapper.AuthzUserRoleMapper;
import com.cu.sso.permission.internal.repository.AuthzRepository;
import com.cu.sso.permission.internal.repository.MybatisAuthzRepository;
import com.cu.sso.server.application.repository.ApplicationPluginInstanceRepository;
import com.cu.sso.server.web.error.GlobalExceptionHandler;
import com.cu.sso.test.support.MybatisTestSupport;
import com.cu.sso.user.directory.DepartmentIdentity;
import com.cu.sso.user.directory.OrganizationDirectory;
import com.cu.sso.user.directory.UserDirectory;
import com.cu.sso.user.directory.UserView;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 通过管理接口端到端验证权限系统、功能、角色、授权、用户角色和预览。
 *
 * @author kewen
 * @since 2026-12-10
 */
class PermissionSystemAdminFlowTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void createsGrantAndPreviewsThroughAdminApi() throws Exception {
        MybatisTestSupport.Context context = MybatisTestSupport.mysql(
                AuthzPermissionSystemMapper.class, AuthzRoleMapper.class, AuthzUserRoleMapper.class,
                AuthzFunctionMapper.class, AuthzFunctionGrantMapper.class, AuthzMenuMapper.class);
        OperationCatalogCodec codec = new OperationCatalogCodec(new ObjectMapper());
        AuthzRepository repository = new MybatisAuthzRepository(
                context.mapper(AuthzPermissionSystemMapper.class),
                context.mapper(AuthzRoleMapper.class),
                context.mapper(AuthzUserRoleMapper.class),
                context.mapper(AuthzFunctionMapper.class),
                context.mapper(AuthzFunctionGrantMapper.class),
                context.mapper(AuthzMenuMapper.class),
                codec);
        UserDirectory userDirectory = mock(UserDirectory.class);
        OrganizationDirectory organizationDirectory = mock(OrganizationDirectory.class);
        UserView user = new UserView(10L, "E0001", "user1", "User One", null, null, true, false, false);
        DepartmentIdentity dept = new DepartmentIdentity(100L, "D001", "研发部", 0L, false);
        when(userDirectory.findById(10L)).thenReturn(Optional.of(user));
        when(userDirectory.findByEmployeeNo("E0001")).thenReturn(Optional.of(user));
        when(organizationDirectory.listUserDepartments(10L)).thenReturn(List.of(dept));
        when(organizationDirectory.listAncestors(100L)).thenReturn(List.of());

        PermissionSystemService systems = new DefaultPermissionSystemService(repository);
        RoleService roles = new DefaultRoleService(repository, userDirectory);
        FunctionService functions = new DefaultFunctionService(repository, codec);
        GrantService grants = new DefaultGrantService(repository, userDirectory, organizationDirectory, codec);
        MenuService menus = new DefaultMenuService(repository, codec);
        PermissionEvaluationService evaluation = new DefaultPermissionEvaluationService(repository, userDirectory,
                organizationDirectory, codec);
        ApplicationPluginInstanceRepository applications = mock(ApplicationPluginInstanceRepository.class);
        when(applications.countBySystemId(org.mockito.ArgumentMatchers.anyLong())).thenReturn(0L);

        PermissionSystemAdminService adminService = new PermissionSystemAdminService(systems, applications);
        PermissionSystemAdminController controller = new PermissionSystemAdminController(
                adminService, roles, functions, grants, menus, evaluation);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        long systemId = dataId(mvc.perform(post("/api/admin/v1/permission-systems")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"hr\",\"name\":\"人力资源\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        long roleId = dataId(mvc.perform(post("/api/admin/v1/permission-systems/" + systemId + "/roles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"admin\",\"name\":\"管理员\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        long functionId = dataId(mvc.perform(post("/api/admin/v1/permission-systems/" + systemId + "/functions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"user","name":"用户管理","operations":[
                                  {"code":"read","name":"查看"},
                                  {"code":"create","name":"新建"}
                                ]}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        mvc.perform(put("/api/admin/v1/permission-systems/" + systemId + "/roles/" + roleId + "/grants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"grants\":[{\"functionId\":\"" + functionId
                                + "\",\"operationCode\":\"read\",\"subject\":\"hr:ROLE:admin\"}]}"))
                .andExpect(status().isOk());

        mvc.perform(put("/api/admin/v1/permission-systems/" + systemId + "/users/10/roles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleIds\":[\"" + roleId + "\"]}"))
                .andExpect(status().isOk());

        String preview = mvc.perform(get("/api/admin/v1/permission-systems/" + systemId + "/preview")
                        .param("employeeNo", "E0001"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode body = MAPPER.readTree(preview);
        assertThat(body.at("/data/operations").toString()).contains("\"user\"").contains("\"read\"");
    }

    private long dataId(String json) {
        return MAPPER.readTree(json).at("/data/id").asLong();
    }
}
