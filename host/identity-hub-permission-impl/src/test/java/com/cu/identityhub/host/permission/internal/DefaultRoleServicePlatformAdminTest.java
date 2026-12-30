package com.cu.identityhub.host.permission.internal;

import com.cu.identityhub.host.application.ApplicationAccessReferenceService;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.permission.RoleView;
import com.cu.identityhub.host.permission.internal.repository.AuthzRepository;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 内置系统管理员角色保护与最后持有者守卫单测。
 *
 * @author kewen
 * @since 2026-12-11
 */
class DefaultRoleServicePlatformAdminTest {

    private static final long BUILTIN_SYSTEM_ID = 70001L;
    private static final long ADMIN_ROLE_ID = 70002L;

    private final AuthzRepository repository = mock(AuthzRepository.class);
    private final UserDirectory userDirectory = mock(UserDirectory.class);
    private final ApplicationAccessReferenceService accessGrantService = mock(ApplicationAccessReferenceService.class);
    private final DefaultRoleService service = new DefaultRoleService(repository, userDirectory, accessGrantService, com.cu.identityhub.test.support.NoopDictionaryValueService.INSTANCE);

    private final PermissionSystemView builtin = new PermissionSystemView(
            BUILTIN_SYSTEM_ID, "identity-hub", "内置权限系统", null, true, true, 1, 1);
    private final RoleView platformAdmin = new RoleView(
            ADMIN_ROLE_ID, BUILTIN_SYSTEM_ID, "platform-admin", "系统管理员", null, true, 1, 1);

    private UserView user(long id, boolean enabled, boolean locked, boolean archived) {
        return new UserView(id, "E" + id, "user" + id, "User " + id, null, null, enabled, locked, archived, null);
    }

    @BeforeEach
    void stubBuiltinAndAdminRole() {
        when(repository.findPermissionSystem(BUILTIN_SYSTEM_ID)).thenReturn(Optional.of(builtin));
        when(repository.findRole(BUILTIN_SYSTEM_ID, ADMIN_ROLE_ID)).thenReturn(Optional.of(platformAdmin));
        when(repository.findRoleByCode(BUILTIN_SYSTEM_ID, "platform-admin")).thenReturn(Optional.of(platformAdmin));
        when(repository.findBuiltinPermissionSystem()).thenReturn(Optional.of(builtin));
    }

    @Test
    void disablingPlatformAdminIsRejected() {
        assertThatThrownBy(() -> service.setEnabled(BUILTIN_SYSTEM_ID, ADMIN_ROLE_ID, false))
                .isInstanceOf(PermissionException.class)
                .hasMessageContaining("BUILTIN_ADMIN_PROTECTED");
        verify(repository, never()).updateRole(org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    void deletingPlatformAdminIsRejected() {
        assertThatThrownBy(() -> service.delete(BUILTIN_SYSTEM_ID, ADMIN_ROLE_ID))
                .isInstanceOf(PermissionException.class)
                .hasMessageContaining("BUILTIN_ADMIN_PROTECTED");
    }

    @Test
    void deletingRoleReferencedByAccessGrantsIsRejected() {
        RoleView ordinary = new RoleView(20L, BUILTIN_SYSTEM_ID, "auditor", "审计员", null, true, 1, 1);
        when(repository.findRole(BUILTIN_SYSTEM_ID, 20L)).thenReturn(Optional.of(ordinary));
        when(repository.listGrants(BUILTIN_SYSTEM_ID, null, null)).thenReturn(List.of());
        when(accessGrantService.hasRoleAccessReference(BUILTIN_SYSTEM_ID, "auditor")).thenReturn(true);

        assertThatThrownBy(() -> service.delete(BUILTIN_SYSTEM_ID, 20L))
                .isInstanceOf(PermissionException.class)
                .hasMessageContaining("HAS_GRANTS");
        verify(repository, never()).deleteRole(BUILTIN_SYSTEM_ID, 20L);
    }

    @Test
    void removingLastPlatformAdminHolderIsRejected() {
        when(userDirectory.findById(30001L)).thenReturn(Optional.of(user(30001L, true, false, false)));
        when(repository.listUserRoles(BUILTIN_SYSTEM_ID, 30001L)).thenReturn(List.of(platformAdmin));
        when(repository.listUserIdsByRoleForUpdate(BUILTIN_SYSTEM_ID, ADMIN_ROLE_ID)).thenReturn(List.of(30001L));

        assertThatThrownBy(() -> service.replaceUserRoles(BUILTIN_SYSTEM_ID, 30001L, List.of()))
                .isInstanceOf(PermissionException.class)
                .hasMessageContaining("LAST_HOLDER_PROTECTED");
        verify(repository, never()).deleteUserRoles(BUILTIN_SYSTEM_ID, 30001L);
    }

    @Test
    void removingOneOfTwoPlatformAdminHoldersIsAllowed() {
        when(userDirectory.findById(30001L)).thenReturn(Optional.of(user(30001L, true, false, false)));
        when(userDirectory.findById(30002L)).thenReturn(Optional.of(user(30002L, true, false, false)));
        when(repository.listUserRoles(BUILTIN_SYSTEM_ID, 30001L)).thenReturn(List.of(platformAdmin));
        when(repository.listUserIdsByRoleForUpdate(BUILTIN_SYSTEM_ID, ADMIN_ROLE_ID))
                .thenReturn(List.of(30001L, 30002L));
        when(repository.listUserRoles(BUILTIN_SYSTEM_ID, 30001L)).thenReturn(List.of(platformAdmin));

        service.replaceUserRoles(BUILTIN_SYSTEM_ID, 30001L, List.of());

        verify(repository).deleteUserRoles(BUILTIN_SYSTEM_ID, 30001L);
    }

    @Test
    void isLastPlatformAdminHolderCountsOnlyValidUsers() {
        when(repository.listUserIdsByRole(BUILTIN_SYSTEM_ID, ADMIN_ROLE_ID)).thenReturn(List.of(30001L, 30002L));
        when(userDirectory.findById(30001L)).thenReturn(Optional.of(user(30001L, true, true, false)));
        when(userDirectory.findById(30002L)).thenReturn(Optional.of(user(30002L, true, false, false)));

        assertThat(service.isLastPlatformAdminHolder(30002L)).isTrue();
        assertThat(service.isLastPlatformAdminHolder(30001L)).isFalse();
    }
}
