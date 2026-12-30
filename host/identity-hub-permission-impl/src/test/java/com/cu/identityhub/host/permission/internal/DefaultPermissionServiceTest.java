package com.cu.identityhub.host.permission.internal;

import com.cu.identityhub.host.permission.AddGrantCommand;
import com.cu.identityhub.host.permission.AllowedOperation;
import com.cu.identityhub.host.permission.CreateFunctionCommand;
import com.cu.identityhub.host.permission.CreateMenuCommand;
import com.cu.identityhub.host.permission.CreatePermissionSystemCommand;
import com.cu.identityhub.host.permission.CreateRoleCommand;
import com.cu.identityhub.host.permission.FunctionService;
import com.cu.identityhub.host.permission.FunctionOperation;
import com.cu.identityhub.host.permission.FunctionView;
import com.cu.identityhub.host.permission.GrantItem;
import com.cu.identityhub.host.permission.GrantService;
import com.cu.identityhub.host.permission.MenuService;
import com.cu.identityhub.host.permission.MenuNode;
import com.cu.identityhub.host.permission.MenuView;
import com.cu.identityhub.host.permission.OperationCatalogCodec;
import com.cu.identityhub.host.permission.PermissionEvaluationService;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionPreview;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.permission.RoleService;
import com.cu.identityhub.host.permission.RoleView;
import com.cu.identityhub.host.permission.internal.mapper.AuthzFunctionGrantMapper;
import com.cu.identityhub.host.permission.internal.mapper.AuthzFunctionMapper;
import com.cu.identityhub.host.permission.internal.mapper.AuthzMenuMapper;
import com.cu.identityhub.host.permission.internal.mapper.AuthzPermissionSystemMapper;
import com.cu.identityhub.host.permission.internal.mapper.AuthzRoleMapper;
import com.cu.identityhub.host.permission.internal.mapper.AuthzUserRoleMapper;
import com.cu.identityhub.host.permission.internal.repository.AuthzRepository;
import com.cu.identityhub.host.permission.internal.repository.MybatisAuthzRepository;
import com.cu.identityhub.test.support.MybatisTestSupport;
import com.cu.identityhub.host.userdirectory.DepartmentIdentity;
import com.cu.identityhub.host.userdirectory.OrganizationDirectory;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 端到端验证权限系统、角色、功能、授权、菜单和预览的 MySQL 持久化行为。
 *
 * @author kewen
 * @since 2026-12-10
 */
class DefaultPermissionServiceTest {

    @Test
    void createsGrantsAndFiltersMenusAcrossTheFullModel() {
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
        UserView user = new UserView(10L, "E0001", "user1", "User One", null, null, true, false, false, null);
        DepartmentIdentity dept = new DepartmentIdentity(100L, "D001", "研发部", 0L, false);
        when(userDirectory.findById(10L)).thenReturn(Optional.of(user));
        when(userDirectory.findByEmployeeNo("E0001")).thenReturn(Optional.of(user));
        when(organizationDirectory.listUserDepartments(10L)).thenReturn(List.of(dept));
        when(organizationDirectory.listAncestors(100L)).thenReturn(List.of());

        PermissionSystemService systems = new DefaultPermissionSystemService(repository);
        RoleService roles = new DefaultRoleService(repository, userDirectory,
                mock(com.cu.identityhub.host.application.ApplicationAccessReferenceService.class), com.cu.identityhub.test.support.NoopDictionaryValueService.INSTANCE);
        FunctionService functions = new DefaultFunctionService(repository, codec);
        GrantService grants = new DefaultGrantService(repository, userDirectory, organizationDirectory, codec);
        MenuService menus = new DefaultMenuService(repository, codec);
        PermissionEvaluationService evaluation = new DefaultPermissionEvaluationService(repository, userDirectory,
                organizationDirectory, codec);

        PermissionSystemView system = systems.create(new CreatePermissionSystemCommand("hr", "人力资源", null));
        RoleView role = roles.create(system.id(), new CreateRoleCommand("admin", "管理员", null, null));
        FunctionView function = functions.create(system.id(), new CreateFunctionCommand("user", "用户管理", null,
                List.of(new FunctionOperation("read", "查看", null),
                        new FunctionOperation("create", "新建", null))));
        roles.replaceUserRoles(system.id(), 10L, List.of(role.id()));
        grants.add(system.id(), new AddGrantCommand(function.id(), "read", "ROLE:hr:admin", null));

        MenuView root = menus.create(system.id(), new CreateMenuCommand(0L, "root", "用户管理", "DIRECTORY",
                null, null, null, null, 1, false, null, null, null, null));
        MenuView list = menus.create(system.id(), new CreateMenuCommand(root.id(), "user.list", "用户列表",
                "MENU", "/hr/users", null, null, null, 1, false, null, function.id(), "read", null));
        menus.create(system.id(), new CreateMenuCommand(list.id(), "user.create", "新建用户",
                "BUTTON", null, null, null, null, 1, false, null, function.id(), "create", null));

        PermissionPreview preview = evaluation.preview(system.id(), "E0001");
        assertThat(preview.operations()).contains(new AllowedOperation("user", "read"));
        assertThat(preview.operations()).doesNotContain(new AllowedOperation("user", "create"));
        assertThat(preview.menus()).hasSize(1);
        assertThat(preview.menus().get(0).children()).hasSize(1);
        assertThat(preview.menus().get(0).children().get(0).children()).isEmpty();

        grants.replaceRoleGrants(system.id(), role.id(), List.of(
                new GrantItem(function.id(), "*", null, null)));
        PermissionPreview all = evaluation.preview(system.id(), "E0001");
        assertThat(all.operations()).contains(
                new AllowedOperation("user", "read"),
                new AllowedOperation("user", "create"));
        assertThat(all.menus().get(0).children().get(0).children()).hasSize(1);

        assertThatThrownBy(() -> roles.delete(system.id(), role.id()))
                .isInstanceOf(PermissionException.class)
                .extracting("code").isEqualTo("ROLE_HAS_GRANTS");
        assertThatThrownBy(() -> systems.delete(system.id()))
                .isInstanceOf(PermissionException.class)
                .extracting("code").isEqualTo("PERMISSION_SYSTEM_HAS_REFERENCES");

        functions.delete(system.id(), function.id());
        assertThat(functions.list(system.id(), false)).isEmpty();
        assertThat(evaluation.filterMenus(system.id(), "E0001")).isEmpty();
    }
}
