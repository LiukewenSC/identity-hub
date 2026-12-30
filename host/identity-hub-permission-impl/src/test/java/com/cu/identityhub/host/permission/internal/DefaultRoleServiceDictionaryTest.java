package com.cu.identityhub.host.permission.internal;

import com.cu.identityhub.host.application.ApplicationAccessReferenceService;
import com.cu.identityhub.host.dictionary.DictionaryErrors;
import com.cu.identityhub.host.dictionary.DictionaryException;
import com.cu.identityhub.host.permission.CreateRoleCommand;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.permission.RoleDetailView;
import com.cu.identityhub.host.permission.RoleView;
import com.cu.identityhub.host.permission.UpdateRoleCommand;
import com.cu.identityhub.host.permission.internal.repository.AuthzRepository;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.test.support.InMemoryDictionaryValueService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证权限角色创建、修改、详情、删除与字典值的事务边界和行为。
 *
 * @author kewen
 * @since 2026-12-30
 */
class DefaultRoleServiceDictionaryTest {

    private static final long SYSTEM_ID = 1L;
    private static final long ROLE_ID = 10L;

    private AuthzRepository repository;
    private InMemoryDictionaryValueService dictionary;
    private DefaultRoleService service;

    @BeforeEach
    void setUp() {
        repository = mock(AuthzRepository.class);
        dictionary = new InMemoryDictionaryValueService();
        service = new DefaultRoleService(repository, mock(UserDirectory.class),
                mock(ApplicationAccessReferenceService.class), dictionary);
        when(repository.findPermissionSystem(SYSTEM_ID)).thenReturn(Optional.of(
                new PermissionSystemView(SYSTEM_ID, "hr", "人力资源", null, false, true, 1, 1)));
    }

    @Test
    void createWritesRoleDictionaryInTransaction() throws Exception {
        when(repository.existsRoleCode(SYSTEM_ID, "admin")).thenReturn(false);
        when(repository.insertRole(eq(SYSTEM_ID), any())).thenReturn(role(ROLE_ID, "admin"));

        RoleView created = service.create(SYSTEM_ID, new CreateRoleCommand(
                "admin", "管理员", null, Map.of("title", "主管")));

        assertThat(created.id()).isEqualTo(ROLE_ID);
        assertThat(dictionary.storedValues("ROLE", ROLE_ID)).containsEntry("title", "主管");
        assertThat(DefaultRoleService.class.getMethod("create", long.class, CreateRoleCommand.class)
                .isAnnotationPresent(Transactional.class)).isTrue();
    }

    @Test
    void createDictionaryFailureAbortsCreate() {
        when(repository.existsRoleCode(SYSTEM_ID, "admin")).thenReturn(false);
        when(repository.insertRole(eq(SYSTEM_ID), any())).thenReturn(role(ROLE_ID, "admin"));
        dictionary.failNextReplace(new DictionaryException(DictionaryErrors.VALUE_INVALID, "dicts", "bad"));

        assertThatThrownBy(() -> service.create(SYSTEM_ID, new CreateRoleCommand(
                "admin", "管理员", null, Map.of("title", "bad"))))
                .isInstanceOf(DictionaryException.class);
        assertThat(dictionary.storedValues("ROLE", ROLE_ID)).isEmpty();
    }

    @Test
    void updatePreservesOnNullAndReplacesOnMap() throws Exception {
        when(repository.findRole(SYSTEM_ID, ROLE_ID)).thenReturn(Optional.of(role(ROLE_ID, "admin")));
        dictionary.replaceValues("ROLE", ROLE_ID, Map.of("title", "原值"));

        service.update(SYSTEM_ID, ROLE_ID, new UpdateRoleCommand("新名称", "描述", null));
        assertThat(dictionary.storedValues("ROLE", ROLE_ID)).containsEntry("title", "原值");

        service.update(SYSTEM_ID, ROLE_ID, new UpdateRoleCommand("新名称", "描述", Map.of("title", "新值")));
        assertThat(dictionary.storedValues("ROLE", ROLE_ID)).containsEntry("title", "新值");
        verify(repository, org.mockito.Mockito.times(2)).updateRole(eq(SYSTEM_ID), eq(ROLE_ID),
                eq("新名称"), eq("描述"), anyBoolean());
        assertThat(DefaultRoleService.class.getMethod("update", long.class, long.class, UpdateRoleCommand.class)
                .isAnnotationPresent(Transactional.class)).isTrue();
    }

    @Test
    void detailReturnsEffectiveDictionaryButListDoesNot() {
        RoleView role = role(ROLE_ID, "admin");
        when(repository.findRole(SYSTEM_ID, ROLE_ID)).thenReturn(Optional.of(role));
        when(repository.listRoles(SYSTEM_ID)).thenReturn(List.of(role));
        dictionary.replaceValues("ROLE", ROLE_ID, Map.of("title", "主管"));

        RoleDetailView detail = service.getDetail(SYSTEM_ID, ROLE_ID);
        assertThat(detail.dicts()).containsEntry("title", "主管");
        assertThat(detail.code()).isEqualTo("admin");
        assertThat(service.list(SYSTEM_ID)).containsExactly(role);
        assertThat(RoleView.class.getRecordComponents())
                .noneMatch(component -> component.getName().equals("dicts"));
    }

    @Test
    void sameCodeRolesInDifferentSystemsKeepIndependentValues() {
        long otherSystem = 2L;
        RoleView first = new RoleView(ROLE_ID, SYSTEM_ID, "admin", "管理员", null, true, 1, 1);
        RoleView second = new RoleView(20L, otherSystem, "admin", "管理员", null, true, 1, 1);
        when(repository.findPermissionSystem(otherSystem)).thenReturn(Optional.of(
                new PermissionSystemView(otherSystem, "crm", "客户", null, false, true, 1, 1)));
        when(repository.findRole(SYSTEM_ID, ROLE_ID)).thenReturn(Optional.of(first));
        when(repository.findRole(otherSystem, 20L)).thenReturn(Optional.of(second));
        dictionary.replaceValues("ROLE", ROLE_ID, Map.of("title", "人力资源"));
        dictionary.replaceValues("ROLE", 20L, Map.of("title", "客户系统"));

        assertThat(service.getDetail(SYSTEM_ID, ROLE_ID).dicts()).containsEntry("title", "人力资源");
        assertThat(service.getDetail(otherSystem, 20L).dicts()).containsEntry("title", "客户系统");
    }

    @Test
    void deleteCleansDictionaryAfterRoleDeletion() {
        when(repository.findRole(SYSTEM_ID, ROLE_ID)).thenReturn(Optional.of(role(ROLE_ID, "admin")));
        when(repository.listGrants(SYSTEM_ID, null, null)).thenReturn(List.of());
        dictionary.replaceValues("ROLE", ROLE_ID, Map.of("title", "主管"));

        service.delete(SYSTEM_ID, ROLE_ID);

        verify(repository).deleteRole(SYSTEM_ID, ROLE_ID);
        assertThat(dictionary.storedValues("ROLE", ROLE_ID)).isEmpty();
    }

    @Test
    void deleteRejectedByReferenceOrBuiltinProtectionKeepsDictionary() {
        RoleView role = role(ROLE_ID, "admin");
        when(repository.findRole(SYSTEM_ID, ROLE_ID)).thenReturn(Optional.of(role));
        dictionary.replaceValues("ROLE", ROLE_ID, Map.of("title", "主管"));
        when(repository.listGrants(SYSTEM_ID, null, null)).thenReturn(List.of(
                new com.cu.identityhub.host.permission.GrantView(1L, SYSTEM_ID, 2L, "user", "*",
                        "ROLE:hr:admin", null, 1, 1)));

        assertThatThrownBy(() -> service.delete(SYSTEM_ID, ROLE_ID))
                .isInstanceOf(PermissionException.class);
        assertThat(dictionary.storedValues("ROLE", ROLE_ID)).containsEntry("title", "主管");
        verify(repository, never()).deleteRole(SYSTEM_ID, ROLE_ID);
        verify(repository, never()).deleteRole(anyLong(), eq(ROLE_ID));

        long builtinId = 7L;
        when(repository.findPermissionSystem(builtinId)).thenReturn(Optional.of(
                new PermissionSystemView(builtinId, "identity-hub", "内置", null, true, true, 1, 1)));
        when(repository.findRole(builtinId, 70L)).thenReturn(Optional.of(
                new RoleView(70L, builtinId, "platform-admin", "管理员", null, true, 1, 1)));
        dictionary.replaceValues("ROLE", 70L, Map.of("title", "平台"));
        assertThatThrownBy(() -> service.delete(builtinId, 70L))
                .isInstanceOf(PermissionException.class);
        assertThat(dictionary.storedValues("ROLE", 70L)).containsEntry("title", "平台");
    }

    private static RoleView role(long id, String code) {
        return new RoleView(id, SYSTEM_ID, code, "管理员", null, true, 1, 1);
    }
}
