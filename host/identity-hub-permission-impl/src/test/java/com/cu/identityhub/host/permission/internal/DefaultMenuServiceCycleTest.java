package com.cu.identityhub.host.permission.internal;

import com.cu.identityhub.host.permission.MenuView;
import com.cu.identityhub.host.permission.OperationCatalogCodec;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.permission.UpdateMenuCommand;
import com.cu.identityhub.host.permission.internal.repository.AuthzRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证菜单移动成环判定：后代为父、自身为父与存量脏环均被拒绝且不写库；合法移动在锁内完成。
 *
 * @author kewen
 * @since 2026-12-16
 */
class DefaultMenuServiceCycleTest {

    private final AuthzRepository repository = mock(AuthzRepository.class);
    private final DefaultMenuService menuService = new DefaultMenuService(
            repository, new OperationCatalogCodec(new ObjectMapper()));

    @BeforeEach
    void stubSystem() {
        when(repository.findPermissionSystem(1L)).thenReturn(Optional.of(
                new PermissionSystemView(1L, "hr", "人力资源", null, false, true, 1, 1)));
    }

    @Test
    void movingMenuUnderItsDescendantIsRejectedAsCycle() {
        MenuView root = menu(1L, 0L, "root", "DIRECTORY", null);
        MenuView child = menu(2L, 1L, "child.list", "MENU", "/users");
        MenuView grandChild = menu(3L, 2L, "grand", "DIRECTORY", null);
        stubMenu(root);
        stubMenu(child);
        stubMenu(grandChild);
        when(repository.listMenus(1L, false)).thenReturn(List.of(root, child, grandChild));

        assertThatThrownBy(() -> menuService.update(1L, 1L, moveTo(3L)))
                .isInstanceOf(PermissionException.class)
                .satisfies(error -> assertThat(((PermissionException) error).getCode()).isEqualTo("MENU_CYCLE"));
        verify(repository, never()).updateMenu(any());
    }

    @Test
    void movingMenuUnderItselfIsRejectedAsCycle() {
        MenuView root = menu(1L, 0L, "root", "DIRECTORY", null);
        stubMenu(root);
        when(repository.listMenus(1L, false)).thenReturn(List.of(root));

        assertThatThrownBy(() -> menuService.update(1L, 1L, moveTo(1L)))
                .isInstanceOf(PermissionException.class)
                .satisfies(error -> {
                    assertThat(((PermissionException) error).getCode()).isEqualTo("MENU_CYCLE");
                    assertThat(error.getMessage()).contains("parentId: SELF");
                });
        verify(repository, never()).updateMenu(any());
    }

    @Test
    void existingDirtyCycleOnParentChainIsRejectedInsteadOfLooping() {
        MenuView root = menu(1L, 0L, "root", "DIRECTORY", null);
        MenuView dirtyA = menu(10L, 20L, "dirty.a", "DIRECTORY", null);
        MenuView dirtyB = menu(20L, 10L, "dirty.b", "DIRECTORY", null);
        stubMenu(root);
        stubMenu(dirtyA);
        stubMenu(dirtyB);
        when(repository.listMenus(1L, false)).thenReturn(List.of(root, dirtyA, dirtyB));

        // visited 命中重复节点即拒绝；修复前该用例会沿脏环无限循环。
        assertThatThrownBy(() -> menuService.update(1L, 1L, moveTo(10L)))
                .isInstanceOf(PermissionException.class)
                .satisfies(error -> {
                    assertThat(((PermissionException) error).getCode()).isEqualTo("MENU_CYCLE");
                    assertThat(error.getMessage()).contains("EXISTING_CYCLE");
                });
        verify(repository, never()).updateMenu(any());
    }

    @Test
    void validMoveLocksSystemRowAndUpdatesParent() {
        MenuView child = menu(2L, 1L, "child.list", "MENU", "/users");
        MenuView otherRoot = menu(9L, 0L, "other", "DIRECTORY", null);
        stubMenu(child);
        stubMenu(otherRoot);
        when(repository.listMenus(1L, false)).thenReturn(List.of(child, otherRoot));

        menuService.update(1L, 2L, moveTo(9L));

        verify(repository).lockPermissionSystemRow(1L);
        ArgumentCaptor<MenuView> captor = ArgumentCaptor.forClass(MenuView.class);
        verify(repository).updateMenu(captor.capture());
        assertThat(captor.getValue().parentId()).isEqualTo(9L);
    }

    private void stubMenu(MenuView menu) {
        when(repository.findMenu(1L, menu.id())).thenReturn(Optional.of(menu));
    }

    private UpdateMenuCommand moveTo(long parentId) {
        return new UpdateMenuCommand(parentId, null, null, null, null, null, null, null, null, null,
                null, null, null);
    }

    private MenuView menu(long id, long parentId, String code, String type, String path) {
        return new MenuView(id, 1L, parentId, code, code, type, path, null, null, null,
                1, false, null, null, null, null, false, 1, 1);
    }
}
