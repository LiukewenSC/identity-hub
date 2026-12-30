package com.cu.identityhub.host.permission.internal.repository;

import com.cu.identityhub.host.permission.CreateFunctionCommand;
import com.cu.identityhub.host.permission.CreatePermissionSystemCommand;
import com.cu.identityhub.host.permission.CreateRoleCommand;
import com.cu.identityhub.host.permission.FunctionOperation;
import com.cu.identityhub.host.permission.FunctionView;
import com.cu.identityhub.host.permission.MenuView;
import com.cu.identityhub.host.permission.OperationCatalogCodec;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.permission.RoleView;
import com.cu.identityhub.host.permission.internal.mapper.AuthzFunctionGrantMapper;
import com.cu.identityhub.host.permission.internal.mapper.AuthzFunctionMapper;
import com.cu.identityhub.host.permission.internal.mapper.AuthzMenuMapper;
import com.cu.identityhub.host.permission.internal.mapper.AuthzPermissionSystemMapper;
import com.cu.identityhub.host.permission.internal.mapper.AuthzRoleMapper;
import com.cu.identityhub.host.permission.internal.mapper.AuthzUserRoleMapper;
import com.cu.identityhub.test.support.MybatisTestSupport;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证授权仓储的 CRUD、列表、软删除和角色授权批量替换。
 *
 * @author kewen
 * @since 2026-12-10
 */
class AuthzRepositoryTest {

    @Test
    void repositorySupportsCrudAndRoleGrantReplacement() {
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

        PermissionSystemView system = repository.insertPermissionSystem(
                new CreatePermissionSystemCommand("hr", "人力资源", null));
        assertThat(system.code()).isEqualTo("hr");

        RoleView role = repository.insertRole(system.id(), new CreateRoleCommand("admin", "管理员", null, null));
        assertThat(repository.findRoleByCode(system.id(), "admin")).isPresent();
        assertThat(repository.listRoles(system.id())).extracting(RoleView::code).containsExactly("admin");
        assertThat(repository.existsRoleCode(system.id(), "admin")).isTrue();

        List<FunctionOperation> operations = List.of(
                new FunctionOperation("read", "查看", null),
                new FunctionOperation("create", "新建", null));
        FunctionView function = repository.insertFunction(system.id(),
                new CreateFunctionCommand("user", "用户管理", null, operations), codec.serialize(operations));
        assertThat(function.operations()).extracting(FunctionOperation::code).containsExactly("read", "create");
        assertThat(repository.existsFunctionCode(system.id(), "user")).isTrue();

        repository.updateFunction(system.id(), function.id(), "用户管理", null,
                codec.serialize(List.of(new FunctionOperation("read", "查看", null))), true);
        assertThat(repository.findFunction(system.id(), function.id()).orElseThrow().operations())
                .extracting(FunctionOperation::code)
                .containsExactly("read");

        repository.setFunctionEnabled(system.id(), function.id(), false);
        assertThat(repository.findFunction(system.id(), function.id()).orElseThrow().enabled()).isFalse();
        repository.setFunctionEnabled(system.id(), function.id(), true);

        repository.insertGrant(system.id(), function.id(), "read", "ROLE:hr:admin", null);
        assertThat(repository.listGrants(system.id(), function.id(), null)).hasSize(1);
        assertThat(repository.countGrantsBySubject(system.id(), "ROLE:hr:admin")).isEqualTo(1);

        repository.deleteGrantsBySubject(system.id(), "ROLE:hr:admin");
        repository.insertGrant(system.id(), function.id(), "read", "ROLE:hr:admin", null);
        repository.insertGrant(system.id(), function.id(), "*", "ROLE:hr:admin", null);
        assertThat(repository.listGrants(system.id(), null, role.id()))
                .extracting(grant -> grant.operationCode())
                .containsExactlyInAnyOrder("read", "*");

        repository.insertUserRole(system.id(), 30001L, role.id());
        assertThat(repository.listUserRoles(system.id(), 30001L)).extracting(RoleView::code)
                .containsExactly("admin");
        repository.deleteUserRolesByRole(system.id(), role.id());
        assertThat(repository.listUserRoles(system.id(), 30001L)).isEmpty();

        MenuView menu = repository.insertMenu(new MenuView(
                0L, system.id(), 0L, "hr.employees", "员工管理", "MENU", "/hr/employees",
                null, null, null, 1, false, null, function.id(), "read", null, false, 0, 0));
        assertThat(repository.findMenuByCode(system.id(), "hr.employees")).isPresent();
        assertThat(repository.hasMenuChildren(system.id(), menu.id())).isFalse();
        repository.insertMenu(new MenuView(
                0L, system.id(), menu.id(), "hr.employees.create", "新建员工", "BUTTON", null,
                null, null, null, 1, false, null, function.id(), "create", null, false, 0, 0));
        assertThat(repository.hasMenuChildren(system.id(), menu.id())).isTrue();
        repository.softDeleteMenu(system.id(), menu.id());
        assertThat(repository.findMenu(system.id(), menu.id()).orElseThrow().deleted()).isTrue();

        repository.softDeleteFunction(system.id(), function.id());
        assertThat(repository.listFunctions(system.id(), false)).isEmpty();
        assertThat(repository.listFunctions(system.id(), true)).hasSize(1);
        assertThat(repository.existsFunctionCode(system.id(), "user")).isTrue();

        repository.deleteRole(system.id(), role.id());
        assertThat(repository.findRole(system.id(), role.id())).isEmpty();
    }
}
