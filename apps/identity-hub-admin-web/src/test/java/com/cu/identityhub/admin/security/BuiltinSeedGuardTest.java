package com.cu.identityhub.admin.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.cu.identityhub.host.application.ApplicationAccessReferenceService;
import com.cu.identityhub.host.permission.FunctionOperation;
import com.cu.identityhub.host.permission.FunctionService;
import com.cu.identityhub.host.permission.FunctionView;
import com.cu.identityhub.host.permission.MenuNode;
import com.cu.identityhub.host.permission.MenuService;
import com.cu.identityhub.host.permission.PermissionEvaluationService;
import com.cu.identityhub.host.permission.PermissionSystemAutoConfiguration;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.userdirectory.OrganizationDirectory;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import com.cu.identityhub.test.support.MySqlTestSchema;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.ObjectMapper;

/**
 * 种子对齐守卫（DB 层）：每个接口标注的操作必须存在于内置种子目录、种子管理员判定为真、菜单绑定不悬空。
 *
 * @author kewen
 * @since 2026-12-15
 */
class BuiltinSeedGuardTest {

    @Test
    void annotatedOperationsExistInBuiltinSeedCatalog() throws Exception {
        try (MySqlTestSchema schema = MySqlTestSchema.create()) {
            DataSource dataSource = schema.dataSource();
            UserDirectory userDirectory = mock(UserDirectory.class);
            UserView seedAdmin = new UserView(10001L, "E0001", "admin", "Administrator", null, null, true, false, false, null);
            when(userDirectory.findById(10001L)).thenReturn(Optional.of(seedAdmin));
            when(userDirectory.findByEmployeeNo("E0001")).thenReturn(Optional.of(seedAdmin));
            OrganizationDirectory organizationDirectory = mock(OrganizationDirectory.class);
            when(organizationDirectory.listUserDepartments(10001L)).thenReturn(List.of());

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
                            assertSeedAlignment(context.getBean(PermissionSystemService.class),
                                    context.getBean(FunctionService.class), context.getBean(MenuService.class),
                                    context.getBean(PermissionEvaluationService.class));
                        } catch (Exception e) {
                            throw new AssertionError(e);
                        }
                    });
        }
    }

    private void assertSeedAlignment(PermissionSystemService systems, FunctionService functions,
                                     MenuService menus, PermissionEvaluationService evaluation) {
        PermissionSystemView builtin = systems.findBuiltin();
        Map<String, FunctionView> byCode = functions.list(builtin.id(), false).stream()
                .collect(Collectors.toMap(FunctionView::code, Function.identity()));
        Map<Long, FunctionView> byId = byCode.values().stream()
                .collect(Collectors.toMap(FunctionView::id, Function.identity()));
        List<String> failures = new ArrayList<>();

        for (AdminFunctionScan.ScannedEndpoint endpoint : AdminFunctionScan.scan()) {
            if (endpoint.function() == null) {
                continue;
            }
            String label = endpoint.className() + "#" + endpoint.methodName()
                    + " -> " + endpoint.function() + "." + endpoint.operation();
            FunctionView function = byCode.get(endpoint.function());
            if (function == null) {
                failures.add(label + ": 功能不在内置种子目录");
                continue;
            }
            if (!function.enabled()) {
                failures.add(label + ": 功能已禁用");
            }
            boolean inCatalog = function.operations() != null && function.operations().stream()
                    .map(FunctionOperation::code).anyMatch(endpoint.operation()::equals);
            if (!inCatalog) {
                failures.add(label + ": 操作不在种子操作目录");
            }
            if (!evaluation.hasOperationByUserId(builtin.id(), 10001L,
                    endpoint.function(), endpoint.operation())) {
                failures.add(label + ": 种子管理员判定为假");
            }
        }

        List<MenuNode> flat = new ArrayList<>();
        collect(menus.tree(builtin.id(), false), flat);
        for (MenuNode node : flat) {
            if ("DIRECTORY".equals(node.type()) && node.functionId() != null) {
                failures.add("menu " + node.code() + ": DIRECTORY 不得关联功能");
            }
            if (node.functionId() == null) {
                continue;
            }
            FunctionView function = byId.get(node.functionId());
            if (function == null) {
                failures.add("menu " + node.code() + ": 关联功能不存在");
                continue;
            }
            String op = node.operationCode();
            if (op != null && !"*".equals(op) && function.operations().stream()
                    .map(FunctionOperation::code).noneMatch(op::equals)) {
                failures.add("menu " + node.code() + ": 操作 " + op + " 不在功能目录");
            }
        }

        // 菜单授权对话框会丢失未被节点表示的操作：每个目录操作须有节点表示，或显式豁免（由对话框保留语义兜底）。
        Set<String> exempt = Set.of(
                "department.read", "authz-role.read", "authz-function.read",
                "authz-grant.read", "authz-menu.read");
        Set<String> represented = new HashSet<>();
        for (MenuNode node : flat) {
            if (node.functionId() == null) {
                continue;
            }
            FunctionView fn = byId.get(node.functionId());
            if (fn == null) {
                continue;
            }
            String nodeOp = node.operationCode();
            if (nodeOp == null || "*".equals(nodeOp)) {
                for (FunctionOperation op : fn.operations()) {
                    represented.add(fn.code() + "." + op.code());
                }
            } else {
                represented.add(fn.code() + "." + nodeOp);
            }
        }
        for (FunctionView fn : byCode.values()) {
            if (fn.operations() == null) {
                continue;
            }
            for (FunctionOperation op : fn.operations()) {
                String key = fn.code() + "." + op.code();
                if (!represented.contains(key) && !exempt.contains(key)) {
                    failures.add("operation " + key + ": 无菜单节点表示且未在豁免名单");
                }
            }
        }

        assertThat(failures).as("种子与注解不对齐项").isEmpty();
    }

    private void collect(List<MenuNode> nodes, List<MenuNode> out) {
        if (nodes == null) {
            return;
        }
        for (MenuNode node : nodes) {
            out.add(node);
            collect(node.children(), out);
        }
    }
}
