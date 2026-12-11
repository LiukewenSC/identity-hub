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
                new UserView(10L, "E0002", "user1", "User One", null, null, true, false, false)));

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

        assertThatThrownBy(() -> service.add("corp-app", new AddApplicationAccessGrantCommand(
                ApplicationAccessSubjectType.ROLE, null, null, 20L)))
                .isInstanceOf(PermissionException.class);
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
                new UserView(10L, "E0002", "user1", "User One", null, null, true, false, false)));
        when(accessRepository.existsByInstanceIdAndSubject("corp-app", "USER:E0002")).thenReturn(true);

        assertThatThrownBy(() -> service.add("corp-app", new AddApplicationAccessGrantCommand(
                ApplicationAccessSubjectType.USER, 10L, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("subject: ALREADY_EXISTS");
    }

    @Test
    void addToSystemApplicationIsRejected() {
        ApplicationPluginInstanceBo admin = boundInstance();
        admin.setApplicationPluginInstanceId("identity-hub-admin");
        when(instanceRepository.findByApplicationPluginInstanceIdIncludingDisabled("identity-hub-admin"))
                .thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> service.add("identity-hub-admin", new AddApplicationAccessGrantCommand(
                ApplicationAccessSubjectType.USER, 10L, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("SYSTEM_PROTECTED");
    }

}
