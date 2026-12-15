package com.cu.identityhub.host.permission.internal;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cu.identityhub.host.permission.FunctionOperation;
import com.cu.identityhub.host.permission.FunctionView;
import com.cu.identityhub.host.permission.GrantItem;
import com.cu.identityhub.host.permission.GrantView;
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
import tools.jackson.databind.ObjectMapper;

/**
 * 验证内置系统管理员种子通配授权不可删除、不可整表替换清空，普通授权不受影响。
 *
 * @author kewen
 * @since 2026-12-15
 */
class DefaultGrantServicePlatformProtectionTest {

    private AuthzRepository repository;
    private DefaultGrantService grants;

    private final PermissionSystemView builtin = new PermissionSystemView(
            10001L, "identity-hub", "内置权限系统", null, true, true, 1, 1);
    private final PermissionSystemView external = new PermissionSystemView(
            20001L, "hr", "人力资源", null, false, true, 1, 1);

    @BeforeEach
    void setUp() {
        repository = mock(AuthzRepository.class);
        grants = new DefaultGrantService(repository, mock(UserDirectory.class),
                mock(OrganizationDirectory.class), new OperationCatalogCodec(new ObjectMapper()));
    }

    @Test
    void deletingSeededWildcardGrantOfPlatformAdminIsRejected() {
        GrantView seeded = grant(1L, 10001L, "*", "ROLE:identity-hub:platform-admin");
        when(repository.findPermissionSystem(10001L)).thenReturn(Optional.of(builtin));
        when(repository.findGrant(10001L, 1L)).thenReturn(Optional.of(seeded));

        assertThatThrownBy(() -> grants.delete(10001L, 1L))
                .isInstanceOf(PermissionException.class)
                .hasMessageContaining("PLATFORM_ADMIN_GRANT_PROTECTED");
        verify(repository, never()).deleteGrant(any(Long.class), any(Long.class));
    }

    @Test
    void deletingOrdinaryGrantStillWorks() {
        GrantView ordinary = grant(2L, 10001L, "read", "ROLE:identity-hub:hr-admin");
        when(repository.findPermissionSystem(10001L)).thenReturn(Optional.of(builtin));
        when(repository.findGrant(10001L, 2L)).thenReturn(Optional.of(ordinary));

        grants.delete(10001L, 2L);

        verify(repository).deleteGrant(10001L, 2L);
    }

    @Test
    void deletingWildcardGrantInExternalSystemWorks() {
        GrantView externalGrant = new GrantView(3L, 20001L, 30001L, "user", "*", "ROLE:hr:platform-admin",
                null, 1, 1);
        when(repository.findPermissionSystem(20001L)).thenReturn(Optional.of(external));
        when(repository.findGrant(20001L, 3L)).thenReturn(Optional.of(externalGrant));

        grants.delete(20001L, 3L);

        verify(repository).deleteGrant(20001L, 3L);
    }

    @Test
    void replacingPlatformAdminGrantsIsRejected() {
        RoleView platformAdmin = new RoleView(10001L, 10001L, "platform-admin", "系统管理员", null, true, 1, 1);
        when(repository.findPermissionSystem(10001L)).thenReturn(Optional.of(builtin));
        when(repository.findRole(10001L, 10001L)).thenReturn(Optional.of(platformAdmin));

        assertThatThrownBy(() -> grants.replaceRoleGrants(10001L, 10001L, List.of()))
                .isInstanceOf(PermissionException.class)
                .hasMessageContaining("PLATFORM_ADMIN_GRANT_PROTECTED");
        verify(repository, never()).deleteGrantsBySubject(any(Long.class), any());
    }

    @Test
    void replacingOrdinaryRoleGrantsStillWorks() {
        RoleView hrAdmin = new RoleView(10002L, 10001L, "hr-admin", "人力资源管理员", null, true, 1, 1);
        when(repository.findPermissionSystem(10001L)).thenReturn(Optional.of(builtin));
        when(repository.findRole(10001L, 10002L)).thenReturn(Optional.of(hrAdmin));
        when(repository.findFunction(10001L, 10001L)).thenReturn(Optional.of(new FunctionView(
                10001L, 10001L, "user", "用户管理", null,
                List.of(new FunctionOperation("read", "查看", null)), true, false, 1, 1)));
        when(repository.listGrants(10001L, null, 10002L)).thenReturn(List.of());

        grants.replaceRoleGrants(10001L, 10002L, List.of(new GrantItem(10001L, "read", null, null)));

        verify(repository).deleteGrantsBySubject(10001L, "ROLE:identity-hub:hr-admin");
    }

    private GrantView grant(long id, long systemId, String operation, String subject) {
        return new GrantView(id, systemId, 10001L, "user", operation, subject, null, 1, 1);
    }
}
