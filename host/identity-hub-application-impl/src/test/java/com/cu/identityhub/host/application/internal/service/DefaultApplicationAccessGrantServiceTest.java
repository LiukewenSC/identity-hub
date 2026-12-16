package com.cu.identityhub.host.application.internal.service;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.application.AddApplicationAccessGrantCommand;
import com.cu.identityhub.host.application.domain.ApplicationAccessSubjectType;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.application.internal.repository.ApplicationAccessGrantRepository;
import com.cu.identityhub.host.application.internal.repository.ApplicationPluginInstanceRepository;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSystemErrors;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.permission.RoleService;
import com.cu.identityhub.host.permission.RoleView;
import com.cu.identityhub.host.userdirectory.DepartmentIdentity;
import com.cu.identityhub.host.userdirectory.OrganizationDirectory;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 应用准入维护服务的域规则单测：表达式建构、存在性校验、绑定约束与重复拒绝。
 *
 * @author kewen
 * @since 2026-12-11
 */
class DefaultApplicationAccessGrantServiceTest {

    private final ApplicationPluginInstanceRepository instanceRepository = mock(ApplicationPluginInstanceRepository.class);
    private final ApplicationAccessGrantRepository accessRepository = mock(ApplicationAccessGrantRepository.class);
    private final UserDirectory userDirectory = mock(UserDirectory.class);
    private final OrganizationDirectory organizationDirectory = mock(OrganizationDirectory.class);
    private final PermissionSystemService permissionSystemService = mock(PermissionSystemService.class);
    private final RoleService roleService = mock(RoleService.class);
    private final DefaultApplicationAccessGrantService service = new DefaultApplicationAccessGrantService(
            instanceRepository, accessRepository, userDirectory, organizationDirectory,
            permissionSystemService, roleService);

    private ApplicationPluginInstanceBo boundInstance() {
        ApplicationPluginInstanceBo instance = new ApplicationPluginInstanceBo();
        instance.setApplicationPluginInstanceId("corp-app");
        instance.setApplicationPluginId("oidc");
        instance.setApplicationPluginInstanceKey("corp");
        instance.setName("Corp");
        instance.setEnabled(true);
        instance.setSystemId(5L);
        return instance;
    }

    @BeforeEach
    void stubBoundInstanceAndHrSystem() {
        when(instanceRepository.findByApplicationPluginInstanceIdIncludingDisabled("corp-app"))
                .thenReturn(Optional.of(boundInstance()));
        when(permissionSystemService.get(5L))
                .thenReturn(new PermissionSystemView(5L, "hr", "人力资源", null, false, true, 1, 1));
    }

    @Test
    void addUserBuildsEmployeeSubject() {
        when(userDirectory.findById(10L)).thenReturn(Optional.of(
                new UserView(10L, "E0002", "user1", "User One", null, null, true, false, false, null)));

        service.add("corp-app", new AddApplicationAccessGrantCommand(
                ApplicationAccessSubjectType.USER, 10L, null, null));

        ArgumentCaptor<com.cu.identityhub.host.application.domain.ApplicationAccessGrantBo> captor =
                ArgumentCaptor.forClass(com.cu.identityhub.host.application.domain.ApplicationAccessGrantBo.class);
        verify(accessRepository).insert(captor.capture());
        assertThat(captor.getValue().getSubject()).isEqualTo("USER:E0002");
    }

    @Test
    void addArchivedDepartmentIsRejected() {
        when(organizationDirectory.findById(100L))
                .thenReturn(Optional.of(new DepartmentIdentity(100L, "D001", "研发部", 0L, true)));

        assertThatThrownBy(() -> service.add("corp-app", new AddApplicationAccessGrantCommand(
                ApplicationAccessSubjectType.DEPT, null, 100L, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("subject.dept: ARCHIVED");
    }

    @Test
    void addRoleWithoutBoundSystemIsRejected() {
        ApplicationPluginInstanceBo unbound = boundInstance();
        unbound.setSystemId(null);
        when(instanceRepository.findByApplicationPluginInstanceIdIncludingDisabled("corp-app"))
                .thenReturn(Optional.of(unbound));

        assertThatThrownBy(() -> service.add("corp-app", new AddApplicationAccessGrantCommand(
                ApplicationAccessSubjectType.ROLE, null, null, 20L)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("SYSTEM_NOT_BOUND");
    }

    @Test
    void addDisabledRoleIsRejected() {
        when(roleService.get(5L, 20L)).thenReturn(new RoleView(20L, 5L, "admin", "管理员", null, false, 1, 1));

        assertThatThrownBy(() -> service.add("corp-app", new AddApplicationAccessGrantCommand(
                ApplicationAccessSubjectType.ROLE, null, null, 20L)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("subject.role: DISABLED");
    }

    @Test
    void addCrossSystemRoleIsRejected() {
        when(roleService.get(5L, 20L)).thenThrow(new PermissionException(
                PermissionSystemErrors.ROLE_NOT_FOUND, "roleId", "roleId: NOT_FOUND"));

        // 权限域异常必须在本域边界翻译为本域 BusinessException，不得原样泄漏给调用方。
        assertThatThrownBy(() -> service.add("corp-app", new AddApplicationAccessGrantCommand(
                ApplicationAccessSubjectType.ROLE, null, null, 20L)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("subject.role: NOT_FOUND")
                .satisfies(error -> assertThat(((BusinessException) error).getCode())
                        .isEqualTo("APPLICATION_ACCESS_SUBJECT_UNAVAILABLE"));
    }

    @Test
    void addUserWithInvalidEmployeeNoCodeIsRejectedAsBusinessException() {
        when(userDirectory.findById(10L)).thenReturn(Optional.of(
                new UserView(10L, "E:0001", "user1", "User One", null, null, true, false, false, null)));

        assertThatThrownBy(() -> service.add("corp-app", new AddApplicationAccessGrantCommand(
                ApplicationAccessSubjectType.USER, 10L, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("subject.user: INVALID_CODE");
    }

    @Test
    void addDepartmentWithInvalidDeptCodeIsRejectedAsBusinessException() {
        when(organizationDirectory.findById(100L))
                .thenReturn(Optional.of(new DepartmentIdentity(100L, "D:001", "研发部", 0L, false)));

        assertThatThrownBy(() -> service.add("corp-app", new AddApplicationAccessGrantCommand(
                ApplicationAccessSubjectType.DEPT, null, 100L, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("subject.dept: INVALID_CODE");
    }

    @Test
    void addRoleWhenBoundSystemMissingIsRejectedAsBusinessException() {
        when(permissionSystemService.get(5L)).thenThrow(new PermissionException(
                PermissionSystemErrors.PERMISSION_SYSTEM_NOT_FOUND, "systemId", "systemId: NOT_FOUND"));

        assertThatThrownBy(() -> service.add("corp-app", new AddApplicationAccessGrantCommand(
                ApplicationAccessSubjectType.ROLE, null, null, 20L)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("subject.role: SYSTEM_UNAVAILABLE");
    }

    @Test
    void addRoleWithInvalidRoleCodeIsRejectedAsBusinessException() {
        when(roleService.get(5L, 20L)).thenReturn(new RoleView(20L, 5L, "bad:role", "管理员", null, true, 1, 1));

        assertThatThrownBy(() -> service.add("corp-app", new AddApplicationAccessGrantCommand(
                ApplicationAccessSubjectType.ROLE, null, null, 20L)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("subject: INVALID_CODE");
    }

    @Test
    void addDuplicateKeyOnInsertMapsToAlreadyExists() {
        when(userDirectory.findById(10L)).thenReturn(Optional.of(
                new UserView(10L, "E0002", "user1", "User One", null, null, true, false, false, null)));
        org.mockito.Mockito.doThrow(new org.springframework.dao.DuplicateKeyException("duplicate"))
                .when(accessRepository).insert(any());

        // 先查后插竞态下唯一键冲突映射既有已存在业务错误，并发重复提交不再 500。
        assertThatThrownBy(() -> service.add("corp-app", new AddApplicationAccessGrantCommand(
                ApplicationAccessSubjectType.USER, 10L, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("subject: ALREADY_EXISTS")
                .satisfies(error -> assertThat(((BusinessException) error).getCode())
                        .isEqualTo("APPLICATION_ACCESS_GRANT_ALREADY_EXISTS"));
    }

    @Test
    void addDeptRoleBuildsCombinedSubject() {
        when(organizationDirectory.findById(100L))
                .thenReturn(Optional.of(new DepartmentIdentity(100L, "D001", "研发部", 0L, false)));
        when(roleService.get(5L, 20L)).thenReturn(new RoleView(20L, 5L, "admin", "管理员", null, true, 1, 1));

        service.add("corp-app", new AddApplicationAccessGrantCommand(
                ApplicationAccessSubjectType.DEPT_ROLE, null, 100L, 20L));

        ArgumentCaptor<com.cu.identityhub.host.application.domain.ApplicationAccessGrantBo> captor =
                ArgumentCaptor.forClass(com.cu.identityhub.host.application.domain.ApplicationAccessGrantBo.class);
        verify(accessRepository).insert(captor.capture());
        assertThat(captor.getValue().getSubject()).isEqualTo("DEPT_ROLE:D001:hr:admin");
    }

    @Test
    void addDuplicateIsRejected() {
        when(userDirectory.findById(10L)).thenReturn(Optional.of(
                new UserView(10L, "E0002", "user1", "User One", null, null, true, false, false, null)));
        when(accessRepository.existsByInstanceIdAndSubject("corp-app", "USER:E0002")).thenReturn(true);

        assertThatThrownBy(() -> service.add("corp-app", new AddApplicationAccessGrantCommand(
                ApplicationAccessSubjectType.USER, 10L, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("subject: ALREADY_EXISTS");
    }

    @Test
    void addUserToAdminApplicationIsRejectedRoleOnly() {
        ApplicationPluginInstanceBo admin = boundInstance();
        admin.setApplicationPluginInstanceId("identity-hub-admin");
        admin.setSystemId(null);
        when(instanceRepository.findByApplicationPluginInstanceIdIncludingDisabled("identity-hub-admin"))
                .thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> service.add("identity-hub-admin", new AddApplicationAccessGrantCommand(
                ApplicationAccessSubjectType.USER, 10L, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("ADMIN_ROLE_ONLY");
    }

    @Test
    void addRoleToAdminApplicationUsesBuiltinSystem() {
        ApplicationPluginInstanceBo admin = boundInstance();
        admin.setApplicationPluginInstanceId("identity-hub-admin");
        admin.setSystemId(null);
        when(instanceRepository.findByApplicationPluginInstanceIdIncludingDisabled("identity-hub-admin"))
                .thenReturn(Optional.of(admin));
        when(permissionSystemService.findBuiltin()).thenReturn(
                new com.cu.identityhub.host.permission.PermissionSystemView(70001L, "identity-hub", "内置", null, true, true, 1, 1));
        when(roleService.get(70001L, 70002L))
                .thenReturn(new RoleView(70002L, 70001L, "platform-admin", "系统管理员", null, true, 1, 1));

        service.add("identity-hub-admin", new AddApplicationAccessGrantCommand(
                ApplicationAccessSubjectType.ROLE, null, null, 70002L));

        ArgumentCaptor<com.cu.identityhub.host.application.domain.ApplicationAccessGrantBo> captor =
                ArgumentCaptor.forClass(com.cu.identityhub.host.application.domain.ApplicationAccessGrantBo.class);
        verify(accessRepository).insert(captor.capture());
        assertThat(captor.getValue().getSubject()).isEqualTo("ROLE:identity-hub:platform-admin");
    }

    @Test
    void addToPortalApplicationIsRejected() {
        ApplicationPluginInstanceBo portal = boundInstance();
        portal.setApplicationPluginInstanceId("identity-hub-portal");
        when(instanceRepository.findByApplicationPluginInstanceIdIncludingDisabled("identity-hub-portal"))
                .thenReturn(Optional.of(portal));

        assertThatThrownBy(() -> service.add("identity-hub-portal", new AddApplicationAccessGrantCommand(
                ApplicationAccessSubjectType.USER, 10L, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("SYSTEM_PROTECTED");
    }

    @Test
    void deletePlatformAdminRowIsRejected() {
        ApplicationPluginInstanceBo admin = boundInstance();
        admin.setApplicationPluginInstanceId("identity-hub-admin");
        when(instanceRepository.findByApplicationPluginInstanceIdIncludingDisabled("identity-hub-admin"))
                .thenReturn(Optional.of(admin));
        var row = new com.cu.identityhub.host.application.domain.ApplicationAccessGrantBo();
        row.setId(98L);
        row.setApplicationPluginInstanceId("identity-hub-admin");
        row.setSubject("ROLE:identity-hub:platform-admin");
        when(accessRepository.listByInstanceId("identity-hub-admin")).thenReturn(java.util.List.of(row));

        assertThatThrownBy(() -> service.delete("identity-hub-admin", 98L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("PLATFORM_ADMIN_ROW_PROTECTED");
    }

    @Test
    void deleteLastAdminRoleRowIsRejected() {
        ApplicationPluginInstanceBo admin = boundInstance();
        admin.setApplicationPluginInstanceId("identity-hub-admin");
        when(instanceRepository.findByApplicationPluginInstanceIdIncludingDisabled("identity-hub-admin"))
                .thenReturn(Optional.of(admin));
        when(accessRepository.countRoleRowsByInstanceId("identity-hub-admin")).thenReturn(1L);

        assertThatThrownBy(() -> service.delete("identity-hub-admin", 99L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("LAST_ROLE_ROW_PROTECTED");
        // 删最后一行守卫须先锁实例行串行化，计数在锁后复检，并发删最后两行不会双双放行。
        verify(instanceRepository).lockInstanceRow("identity-hub-admin");
    }

    @Test
    void deleteLocksInstanceRowBeforeCountingAndDeletesWhenRowsRemain() {
        ApplicationPluginInstanceBo admin = boundInstance();
        admin.setApplicationPluginInstanceId("identity-hub-admin");
        when(instanceRepository.findByApplicationPluginInstanceIdIncludingDisabled("identity-hub-admin"))
                .thenReturn(Optional.of(admin));
        var row = new com.cu.identityhub.host.application.domain.ApplicationAccessGrantBo();
        row.setId(99L);
        row.setApplicationPluginInstanceId("identity-hub-admin");
        row.setSubject("ROLE:identity-hub:auditor");
        when(accessRepository.listByInstanceId("identity-hub-admin")).thenReturn(java.util.List.of(row));
        when(accessRepository.countRoleRowsByInstanceId("identity-hub-admin")).thenReturn(2L);

        service.delete("identity-hub-admin", 99L);

        org.mockito.InOrder inOrder = org.mockito.Mockito.inOrder(instanceRepository, accessRepository);
        inOrder.verify(instanceRepository).lockInstanceRow("identity-hub-admin");
        inOrder.verify(accessRepository).countRoleRowsByInstanceId("identity-hub-admin");
        verify(accessRepository).deleteById("identity-hub-admin", 99L);
    }

}
