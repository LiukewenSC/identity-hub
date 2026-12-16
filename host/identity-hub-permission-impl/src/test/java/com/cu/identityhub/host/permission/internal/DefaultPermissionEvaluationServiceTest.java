package com.cu.identityhub.host.permission.internal;

import com.cu.identityhub.host.permission.AllowedOperation;
import com.cu.identityhub.host.permission.FunctionOperation;
import com.cu.identityhub.host.permission.FunctionView;
import com.cu.identityhub.host.permission.GrantView;
import com.cu.identityhub.host.permission.MenuNode;
import com.cu.identityhub.host.permission.MenuView;
import com.cu.identityhub.host.permission.OperationCatalogCodec;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.permission.RoleView;
import com.cu.identityhub.host.permission.internal.repository.AuthzRepository;
import com.cu.identityhub.host.userdirectory.DepartmentIdentity;
import com.cu.identityhub.host.userdirectory.OrganizationDirectory;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * 验证用户主体装载、具体/通配授权和菜单可见性推导。
 *
 * @author kewen
 * @since 2026-12-10
 */
@ExtendWith(MockitoExtension.class)
class DefaultPermissionEvaluationServiceTest {

    @Mock
    private AuthzRepository repository;

    @Mock
    private UserDirectory userDirectory;

    @Mock
    private OrganizationDirectory organizationDirectory;

    private DefaultPermissionEvaluationService evaluation;

    private final PermissionSystemView system =
            new PermissionSystemView(1L, "hr", "人力资源", null, false, true, 1, 1);
    private final UserView user =
            new UserView(10L, "E0001", "user1", "User One", null, null, true, false, false, null);
    private final RoleView admin = new RoleView(20L, 1L, "admin", "管理员", null, true, 1, 1);
    private final RoleView viewer = new RoleView(21L, 1L, "viewer", "查看者", null, true, 1, 1);
    private final DepartmentIdentity dept = new DepartmentIdentity(100L, "D001", "研发部", 0L, false);
    private final DepartmentIdentity childDept = new DepartmentIdentity(101L, "D002", "子部门", 100L, false);
    private final FunctionOperation read = new FunctionOperation("read", "查看", null);
    private final FunctionOperation create = new FunctionOperation("create", "新建", null);
    private final FunctionView function = new FunctionView(30L, 1L, "user", "用户管理", null,
            List.of(read, create), true, false, 1, 1);

    @BeforeEach
    void setUp() {
        evaluation = new DefaultPermissionEvaluationService(repository, userDirectory, organizationDirectory,
                new OperationCatalogCodec(new ObjectMapper()));
    }

    @Test
    void loadsUserRoleDeptRelationAndDeptRoleSubjects() {
        stubSystemAndUser();
        when(repository.listUserRoles(1L, 10L)).thenReturn(List.of(admin, viewer));
        when(organizationDirectory.listUserDepartments(10L)).thenReturn(List.of(dept, childDept));
        when(organizationDirectory.listAncestors(100L)).thenReturn(List.of());
        when(organizationDirectory.listAncestors(101L)).thenReturn(List.of(dept));

        List<String> subjects = evaluation.listSubjects(1L, "E0001");

        assertThat(subjects).contains(
                "USER:E0001",
                "ROLE:hr:admin",
                "ROLE:hr:viewer",
                "DEPT:D001",
                "DEPT:D002",
                "RELATIONDEPT:D001",
                "DEPT_ROLE:D001:hr:admin",
                "DEPT_ROLE:D001:hr:viewer",
                "DEPT_ROLE:D002:hr:admin",
                "DEPT_ROLE:D002:hr:viewer");
    }

    @Test
    void loadsSubjectsByUserIdConsistentlyWithEmployeeNo() {
        stubSystemAndUser();
        when(userDirectory.findById(10L)).thenReturn(Optional.of(user));
        when(repository.listUserRoles(1L, 10L)).thenReturn(List.of(admin));
        when(organizationDirectory.listUserDepartments(10L)).thenReturn(List.of(dept));
        when(organizationDirectory.listAncestors(100L)).thenReturn(List.of());

        assertThat(evaluation.listSubjectsByUserId(1L, 10L))
                .containsExactlyInAnyOrderElementsOf(evaluation.listSubjects(1L, "E0001"))
                .contains("USER:E0001", "ROLE:hr:admin", "DEPT:D001", "DEPT_ROLE:D001:hr:admin");
    }

    @Test
    void returnsEmptySubjectsForUnavailableUserById() {
        stubSystemAndUser();
        when(userDirectory.findById(999L)).thenReturn(Optional.empty());
        assertThat(evaluation.listSubjectsByUserId(1L, 999L)).isEmpty();

        UserView archived = new UserView(10L, "E0001", "user1", "User One", null, null, true, false, true, null);
        when(userDirectory.findByEmployeeNo("E0001")).thenReturn(Optional.of(archived));
        when(userDirectory.findById(10L)).thenReturn(Optional.of(archived));
        assertThat(evaluation.listSubjectsByUserId(1L, 10L)).isEmpty();
    }

    @Test
    void returnsEmptySubjectsByUserIdWhenSystemDisabled() {
        PermissionSystemView disabled = new PermissionSystemView(1L, "hr", "人力资源", null, false, false, 1, 1);
        when(repository.findPermissionSystem(1L)).thenReturn(Optional.of(disabled));
        when(userDirectory.findById(10L)).thenReturn(Optional.of(user));

        assertThat(evaluation.listSubjectsByUserId(1L, 10L)).isEmpty();
    }

    @Test
    void skipsDisabledRolesAndArchivedUsers() {
        stubSystemAndUser();
        when(repository.listUserRoles(1L, 10L)).thenReturn(List.of(
                new RoleView(20L, 1L, "admin", "管理员", null, false, 1, 1)));
        when(organizationDirectory.listUserDepartments(10L)).thenReturn(List.of(dept));
        lenient().when(organizationDirectory.listAncestors(100L)).thenReturn(List.of());

        assertThat(evaluation.listSubjects(1L, "E0001")).contains("USER:E0001").doesNotContain("ROLE:hr:admin");

        UserView archived = new UserView(10L, "E0001", "user1", "User One", null, null, true, false, true, null);
        when(userDirectory.findByEmployeeNo("E0001")).thenReturn(Optional.of(archived));
        assertThat(evaluation.listSubjects(1L, "E0001")).isEmpty();
    }

    @Test
    void checksSpecificAndWildcardGrants() {
        stubSystemAndUser();
        when(repository.listUserRoles(1L, 10L)).thenReturn(List.of(admin, viewer));
        when(organizationDirectory.listUserDepartments(10L)).thenReturn(List.of(dept));
        when(organizationDirectory.listAncestors(100L)).thenReturn(List.of());
        when(repository.findFunctionByCode(1L, "user")).thenReturn(Optional.of(function));
        List<GrantView> grants = List.of(
                grant(40L, "read", "ROLE:hr:admin"),
                grant(41L, "*", "ROLE:hr:viewer"));
        when(repository.listGrants(1L, 30L, null)).thenReturn(grants);
        when(repository.listFunctions(1L, false)).thenReturn(List.of(function));
        when(repository.listGrants(1L, null, null)).thenReturn(grants);

        assertThat(evaluation.hasOperation(1L, "E0001", "user", "read")).isTrue();
        assertThat(evaluation.hasOperation(1L, "E0001", "user", "create")).isTrue();
        assertThat(evaluation.hasOperation(1L, "E0001", "user", "delete")).isFalse();
        assertThat(evaluation.listAllowedOperations(1L, "E0001")).containsExactly(
                new AllowedOperation("user", "create"),
                new AllowedOperation("user", "read"));
    }

    @Test
    void checksOperationByUserIdConsistentlyWithEmployeeNo() {
        stubSystemAndUser();
        when(userDirectory.findById(10L)).thenReturn(Optional.of(user));
        when(repository.listUserRoles(1L, 10L)).thenReturn(List.of(admin));
        when(organizationDirectory.listUserDepartments(10L)).thenReturn(List.of(dept));
        when(organizationDirectory.listAncestors(100L)).thenReturn(List.of());
        when(repository.findFunctionByCode(1L, "user")).thenReturn(Optional.of(function));
        when(repository.listGrants(1L, 30L, null)).thenReturn(List.of(grant(40L, "read", "ROLE:hr:admin")));

        assertThat(evaluation.hasOperationByUserId(1L, 10L, "user", "read")).isTrue();
        assertThat(evaluation.hasOperationByUserId(1L, 10L, "user", "create")).isFalse();
        assertThat(evaluation.hasOperationByUserId(1L, 999L, "user", "read")).isFalse();

        UserView archived = new UserView(10L, "E0001", "user1", "User One", null, null, true, false, true, null);
        when(userDirectory.findById(10L)).thenReturn(Optional.of(archived));
        assertThat(evaluation.hasOperationByUserId(1L, 10L, "user", "read")).isFalse();
    }

    @Test
    void filtersMenusByFunctionOperationAndKeepsHiddenAuthorizedNodes() {
        stubSystemAndUser();
        when(repository.listUserRoles(1L, 10L)).thenReturn(List.of(admin));
        when(organizationDirectory.listUserDepartments(10L)).thenReturn(List.of(dept));
        when(organizationDirectory.listAncestors(100L)).thenReturn(List.of());
        when(repository.listFunctions(1L, false)).thenReturn(List.of(function));
        when(repository.listGrants(1L, null, null)).thenReturn(List.of(
                grant(40L, "read", "ROLE:hr:admin")));
        when(repository.listMenus(1L, false)).thenReturn(List.of(
                menu(1L, 0L, "root", "用户管理", "DIRECTORY", null, null, false),
                menu(2L, 1L, "user.list", "用户列表", "MENU", 30L, "read", false),
                menu(3L, 2L, "user.create", "新建用户", "BUTTON", 30L, "create", false),
                menu(4L, 1L, "audit", "审计", "MENU", null, null, true)));

        List<MenuNode> tree = evaluation.filterMenus(1L, "E0001");

        assertThat(tree).hasSize(1);
        // 未绑定功能的审计菜单失败关闭，不进入过滤结果。
        assertThat(tree.get(0).children()).extracting(MenuNode::code)
                .containsExactly("user.list");
        assertThat(tree.get(0).children().get(0).children()).isEmpty();
    }

    @Test
    void hidesUnboundMenuButtonAndExternalNodes() {
        stubSystemAndUser();
        when(repository.listUserRoles(1L, 10L)).thenReturn(List.of(admin));
        when(organizationDirectory.listUserDepartments(10L)).thenReturn(List.of(dept));
        when(organizationDirectory.listAncestors(100L)).thenReturn(List.of());
        when(repository.listFunctions(1L, false)).thenReturn(List.of(function));
        when(repository.listGrants(1L, null, null)).thenReturn(List.of(
                grant(40L, "read", "ROLE:hr:admin")));
        when(repository.listMenus(1L, false)).thenReturn(List.of(
                menu(1L, 0L, "root", "根目录", "DIRECTORY", null, null, false),
                menu(2L, 1L, "user.list", "用户列表", "MENU", 30L, "read", false),
                menu(3L, 1L, "planned", "规划页", "MENU", null, null, false),
                menu(4L, 1L, "ext.link", "外链", "EXTERNAL", null, null, false),
                menu(5L, 1L, "some.button", "无功能按钮", "BUTTON", null, null, true)));

        List<MenuNode> tree = evaluation.filterMenus(1L, "E0001");

        assertThat(tree).hasSize(1);
        assertThat(tree.get(0).children()).extracting(MenuNode::code).containsExactly("user.list");
    }

    @Test
    void hidesDirectoryWhoseOnlyChildrenAreUnbound() {
        stubSystemAndUser();
        when(repository.listUserRoles(1L, 10L)).thenReturn(List.of(admin));
        when(organizationDirectory.listUserDepartments(10L)).thenReturn(List.of(dept));
        when(organizationDirectory.listAncestors(100L)).thenReturn(List.of());
        when(repository.listFunctions(1L, false)).thenReturn(List.of(function));
        when(repository.listGrants(1L, null, null)).thenReturn(List.of(
                grant(40L, "read", "ROLE:hr:admin")));
        when(repository.listMenus(1L, false)).thenReturn(List.of(
                menu(1L, 0L, "root", "根目录", "DIRECTORY", null, null, false),
                menu(2L, 1L, "user.list", "用户列表", "MENU", 30L, "read", false),
                menu(3L, 0L, "plannedOnly", "仅规划目录", "DIRECTORY", null, null, false),
                menu(4L, 3L, "planned", "规划页", "MENU", null, null, false)));

        List<MenuNode> tree = evaluation.filterMenus(1L, "E0001");

        assertThat(tree).extracting(MenuNode::code).containsExactly("root");
    }

    @Test
    void returnsEmptyTreeWhenNoGrantsCoverAnyMenu() {
        stubSystemAndUser();
        when(repository.listUserRoles(1L, 10L)).thenReturn(List.of(admin));
        when(organizationDirectory.listUserDepartments(10L)).thenReturn(List.of(dept));
        when(organizationDirectory.listAncestors(100L)).thenReturn(List.of());
        when(repository.listFunctions(1L, false)).thenReturn(List.of(function));
        when(repository.listGrants(1L, null, null)).thenReturn(List.of());
        when(repository.listMenus(1L, false)).thenReturn(List.of(
                menu(1L, 0L, "root", "根目录", "DIRECTORY", null, null, false),
                menu(2L, 1L, "user.list", "用户列表", "MENU", 30L, "read", false),
                menu(3L, 1L, "planned", "规划页", "MENU", null, null, false)));

        assertThat(evaluation.filterMenus(1L, "E0001")).isEmpty();
    }

    @Test
    void skipsSubjectWithInvalidEmployeeNoButKeepsValidSubjects() {
        UserView dirty = new UserView(10L, "E:0001", "user1", "User One", null, null, true, false, false, null);
        when(repository.findPermissionSystem(1L)).thenReturn(Optional.of(system));
        when(userDirectory.findByEmployeeNo("E:0001")).thenReturn(Optional.of(dirty));
        when(repository.listUserRoles(1L, 10L)).thenReturn(List.of(admin));
        when(organizationDirectory.listUserDepartments(10L)).thenReturn(List.of(dept));
        when(organizationDirectory.listAncestors(100L)).thenReturn(List.of());

        // 存量脏工号只跳过 USER 主体，角色/部门主体照常装载，整次判定不抛错。
        assertThat(evaluation.listSubjects(1L, "E:0001"))
                .containsExactlyInAnyOrder("ROLE:hr:admin", "DEPT:D001", "DEPT_ROLE:D001:hr:admin");
    }

    @Test
    void skipsSubjectsWithInvalidDeptAndRoleCodes() {
        stubSystemAndUser();
        RoleView dirtyRole = new RoleView(22L, 1L, "bad:role", "坏角色", null, true, 1, 1);
        DepartmentIdentity dirtyDept = new DepartmentIdentity(102L, "D:002", "坏部门", 100L, false);
        when(repository.listUserRoles(1L, 10L)).thenReturn(List.of(admin, dirtyRole));
        when(organizationDirectory.listUserDepartments(10L)).thenReturn(List.of(dept, dirtyDept));
        when(organizationDirectory.listAncestors(100L)).thenReturn(List.of());
        when(organizationDirectory.listAncestors(102L)).thenReturn(List.of(dept));

        assertThat(evaluation.listSubjects(1L, "E0001")).containsExactlyInAnyOrder(
                "USER:E0001",
                "ROLE:hr:admin",
                "DEPT:D001",
                "RELATIONDEPT:D001",
                "DEPT_ROLE:D001:hr:admin");
    }

    @Test
    void skipsRoleSubjectsWhenSystemCodeInvalid() {
        PermissionSystemView dirtySystem = new PermissionSystemView(1L, "bad:sys", "坏系统", null, false, true, 1, 1);
        when(repository.findPermissionSystem(1L)).thenReturn(Optional.of(dirtySystem));
        when(userDirectory.findByEmployeeNo("E0001")).thenReturn(Optional.of(user));
        when(repository.listUserRoles(1L, 10L)).thenReturn(List.of(admin));
        when(organizationDirectory.listUserDepartments(10L)).thenReturn(List.of(dept));
        when(organizationDirectory.listAncestors(100L)).thenReturn(List.of());

        // 系统 code 非法时 ROLE/DEPT_ROLE 跳过，无系统段的 USER/DEPT 仍装载。
        assertThat(evaluation.listSubjects(1L, "E0001"))
                .containsExactlyInAnyOrder("USER:E0001", "DEPT:D001");
    }

    private void stubSystemAndUser() {
        when(repository.findPermissionSystem(1L)).thenReturn(Optional.of(system));
        when(userDirectory.findByEmployeeNo("E0001")).thenReturn(Optional.of(user));
    }

    private GrantView grant(long id, String operationCode, String subject) {
        return new GrantView(id, 1L, 30L, "user", operationCode, subject, null, 1, 1);
    }

    private MenuView menu(long id, long parentId, String code, String name, String type,
                          Long functionId, String operationCode, boolean hidden) {
        return new MenuView(id, 1L, parentId, code, name, type, "/" + code, null, null, null,
                1, hidden, null, functionId, operationCode, null, false, 1, 1);
    }
}
