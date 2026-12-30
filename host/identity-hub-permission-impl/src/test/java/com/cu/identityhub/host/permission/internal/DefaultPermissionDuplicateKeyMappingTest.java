package com.cu.identityhub.host.permission.internal;

import com.cu.identityhub.host.application.ApplicationAccessReferenceService;
import com.cu.identityhub.host.permission.AddGrantCommand;
import com.cu.identityhub.host.permission.CreateFunctionCommand;
import com.cu.identityhub.host.permission.CreateMenuCommand;
import com.cu.identityhub.host.permission.CreatePermissionSystemCommand;
import com.cu.identityhub.host.permission.CreateRoleCommand;
import com.cu.identityhub.host.permission.FunctionOperation;
import com.cu.identityhub.host.permission.FunctionView;
import com.cu.identityhub.host.permission.OperationCatalogCodec;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.permission.RoleView;
import com.cu.identityhub.host.permission.internal.repository.AuthzRepository;
import com.cu.identityhub.host.userdirectory.OrganizationDirectory;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 并发重复提交下唯一键冲突统一映射为既有「已存在」业务错误：先查后插竞态窗口由仓储唯一键兜底，
 * 各创建路径不再把 `DuplicateKeyException` 泄漏为 500。
 *
 * @author kewen
 * @since 2026-12-16
 */
class DefaultPermissionDuplicateKeyMappingTest {

    private static final long SYSTEM_ID = 1L;

    private final AuthzRepository repository = mock(AuthzRepository.class);
    private final OperationCatalogCodec codec = new OperationCatalogCodec(new ObjectMapper());

    private final DefaultRoleService roles = new DefaultRoleService(repository,
            mock(UserDirectory.class), mock(ApplicationAccessReferenceService.class), com.cu.identityhub.test.support.NoopDictionaryValueService.INSTANCE);
    private final DefaultFunctionService functions = new DefaultFunctionService(repository, codec);
    private final DefaultMenuService menus = new DefaultMenuService(repository, codec);
    private final DefaultPermissionSystemService systems = new DefaultPermissionSystemService(repository);
    private final DefaultGrantService grants = new DefaultGrantService(repository,
            mock(UserDirectory.class), mock(OrganizationDirectory.class), codec);

    @BeforeEach
    void stubSystem() {
        when(repository.findPermissionSystem(SYSTEM_ID)).thenReturn(Optional.of(
                new PermissionSystemView(SYSTEM_ID, "hr", "人力资源", null, false, true, 1, 1)));
    }

    @Test
    void createRoleDuplicateKeyMapsToAlreadyExists() {
        doThrow(new DuplicateKeyException("duplicate"))
                .when(repository).insertRole(anyLong(), any());

        assertThatThrownBy(() -> roles.create(SYSTEM_ID, new CreateRoleCommand("admin", "管理员", null, null)))
                .isInstanceOf(PermissionException.class)
                .satisfies(error -> {
                    assertThat(((PermissionException) error).getCode()).isEqualTo("ROLE_ALREADY_EXISTS");
                    assertThat(error.getMessage()).contains("code: ALREADY_EXISTS");
                });
    }

    @Test
    void createFunctionDuplicateKeyMapsToAlreadyExists() {
        doThrow(new DuplicateKeyException("duplicate"))
                .when(repository).insertFunction(anyLong(), any(), any());
        CreateFunctionCommand command = new CreateFunctionCommand("user", "用户管理", null,
                List.of(new FunctionOperation("read", "查看", null)));

        assertThatThrownBy(() -> functions.create(SYSTEM_ID, command))
                .isInstanceOf(PermissionException.class)
                .satisfies(error -> {
                    assertThat(((PermissionException) error).getCode()).isEqualTo("FUNCTION_ALREADY_EXISTS");
                    assertThat(error.getMessage()).contains("code: ALREADY_EXISTS");
                });
    }

    @Test
    void createMenuDuplicateKeyMapsToAlreadyExists() {
        doThrow(new DuplicateKeyException("duplicate"))
                .when(repository).insertMenu(any());
        CreateMenuCommand command = new CreateMenuCommand(0L, "root", "用户管理", "DIRECTORY",
                null, null, null, null, 1, false, null, null, null, null);

        assertThatThrownBy(() -> menus.create(SYSTEM_ID, command))
                .isInstanceOf(PermissionException.class)
                .satisfies(error -> {
                    assertThat(((PermissionException) error).getCode()).isEqualTo("MENU_ALREADY_EXISTS");
                    assertThat(error.getMessage()).contains("code: ALREADY_EXISTS");
                });
    }

    @Test
    void createPermissionSystemDuplicateKeyMapsToAlreadyExists() {
        doThrow(new DuplicateKeyException("duplicate"))
                .when(repository).insertPermissionSystem(any());

        assertThatThrownBy(() -> systems.create(new CreatePermissionSystemCommand("hr", "人力资源", null)))
                .isInstanceOf(PermissionException.class)
                .satisfies(error -> {
                    assertThat(((PermissionException) error).getCode())
                            .isEqualTo("PERMISSION_SYSTEM_ALREADY_EXISTS");
                    assertThat(error.getMessage()).contains("code: ALREADY_EXISTS");
                });
    }

    @Test
    void addGrantDuplicateKeyMapsToAlreadyExists() {
        when(repository.findFunction(SYSTEM_ID, 100L)).thenReturn(Optional.of(new FunctionView(
                100L, SYSTEM_ID, "user", "用户管理", null,
                List.of(new FunctionOperation("read", "查看", null)), true, false, 1, 1)));
        when(repository.findRoleByCode(SYSTEM_ID, "admin")).thenReturn(Optional.of(
                new RoleView(20L, SYSTEM_ID, "admin", "管理员", null, true, 1, 1)));
        doThrow(new DuplicateKeyException("duplicate"))
                .when(repository).insertGrant(anyLong(), anyLong(), any(), any(), any());
        AddGrantCommand command = new AddGrantCommand(100L, "read", "ROLE:hr:admin", null);

        assertThatThrownBy(() -> grants.add(SYSTEM_ID, command))
                .isInstanceOf(PermissionException.class)
                .satisfies(error -> {
                    assertThat(((PermissionException) error).getCode()).isEqualTo("GRANT_ALREADY_EXISTS");
                    assertThat(error.getMessage()).contains("grant: ALREADY_EXISTS");
                });
    }
}
