package com.cu.identityhub.admin.permission;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.cu.identityhub.host.permission.FunctionService;
import com.cu.identityhub.host.permission.GrantService;
import com.cu.identityhub.host.permission.MenuService;
import com.cu.identityhub.host.permission.PermissionEvaluationService;
import com.cu.identityhub.host.permission.PermissionSystemAutoConfiguration;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.host.permission.RoleService;
import com.cu.identityhub.host.userdirectory.DepartmentIdentity;
import com.cu.identityhub.host.userdirectory.OrganizationDirectory;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import com.cu.identityhub.test.support.MySqlTestSchema;
import com.cu.identityhub.host.application.ApplicationAccessReferenceService;
import com.cu.identityhub.host.application.ApplicationInstanceManagementService;
import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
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
 * 权限域服务经其自动装配取得（类型为 api 接口），不直接装配 internal 实现。
 *
 * @author kewen
 * @since 2026-12-10
 */
class PermissionSystemAdminFlowTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void createsGrantAndPreviewsThroughAdminApi() throws Exception {
        try (MySqlTestSchema schema = MySqlTestSchema.create()) {
            DataSource dataSource = schema.dataSource();
            UserDirectory userDirectory = mock(UserDirectory.class);
            OrganizationDirectory organizationDirectory = mock(OrganizationDirectory.class);
            UserView user = new UserView(10L, "E0001", "user1", "User One", null, null, true, false, false, null);
            DepartmentIdentity dept = new DepartmentIdentity(100L, "D001", "研发部", 0L, false);
            when(userDirectory.findById(10L)).thenReturn(Optional.of(user));
            when(userDirectory.findByEmployeeNo("E0001")).thenReturn(Optional.of(user));
            when(organizationDirectory.listUserDepartments(10L)).thenReturn(List.of(dept));
            when(organizationDirectory.listAncestors(100L)).thenReturn(List.of());

            new ApplicationContextRunner()
                    .withBean(DataSource.class, () -> dataSource)
                    .withBean(ObjectMapper.class, ObjectMapper::new)
                    .withBean(PlatformTransactionManager.class, () -> new DataSourceTransactionManager(dataSource))
                    .withBean(UserDirectory.class, () -> userDirectory)
                    .withBean(OrganizationDirectory.class, () -> organizationDirectory)
                    .withBean(ApplicationAccessReferenceService.class,
                            () -> mock(ApplicationAccessReferenceService.class))
                    .withBean(com.cu.identityhub.host.dictionary.DictionaryValueService.class,
                            () -> com.cu.identityhub.test.support.NoopDictionaryValueService.INSTANCE)
                    .withPropertyValues("mybatis-plus.global-config.banner=false")
                    .withConfiguration(AutoConfigurations.of(
                            MybatisPlusAutoConfiguration.class, PermissionSystemAutoConfiguration.class))
                    .run(context -> {
                        try {
                            runFlow(context);
                        } catch (Exception e) {
                            throw new AssertionError(e);
                        }
                    });
        }
    }

    private void runFlow(ConfigurableApplicationContext context) throws Exception {
        PermissionSystemService systems = context.getBean(PermissionSystemService.class);
        RoleService roles = context.getBean(RoleService.class);
        FunctionService functions = context.getBean(FunctionService.class);
        GrantService grants = context.getBean(GrantService.class);
        MenuService menus = context.getBean(MenuService.class);
        PermissionEvaluationService evaluation = context.getBean(PermissionEvaluationService.class);
        ApplicationInstanceManagementService applications = mock(ApplicationInstanceManagementService.class);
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
                                + "\",\"operationCode\":\"read\",\"subject\":\"ROLE:hr:admin\"}]}"))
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
