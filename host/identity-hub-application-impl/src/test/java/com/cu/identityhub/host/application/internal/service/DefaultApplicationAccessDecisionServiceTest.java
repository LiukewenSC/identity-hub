package com.cu.identityhub.host.application.internal.service;

import com.cu.identityhub.host.application.domain.ApplicationAccessGrantBo;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.application.internal.repository.ApplicationAccessGrantRepository;
import com.cu.identityhub.host.application.internal.repository.ApplicationPluginInstanceRepository;
import com.cu.identityhub.host.permission.PermissionEvaluationService;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.userdirectory.DepartmentIdentity;
import com.cu.identityhub.host.userdirectory.OrganizationDirectory;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 应用准入判定单测：五型命中、失败关闭、系统应用特判与管理员不豁免；批量装载只查一次、内置主体懒装载。
 *
 * @author kewen
 * @since 2026-12-11
 */
class DefaultApplicationAccessDecisionServiceTest {

    private final ApplicationPluginInstanceRepository instanceRepository = mock(ApplicationPluginInstanceRepository.class);
    private final ApplicationAccessGrantRepository accessRepository = mock(ApplicationAccessGrantRepository.class);
    private final UserDirectory userDirectory = mock(UserDirectory.class);
    private final OrganizationDirectory organizationDirectory = mock(OrganizationDirectory.class);
    private final PermissionEvaluationService evaluationService = mock(PermissionEvaluationService.class);
    private final PermissionSystemService permissionSystemService = mock(PermissionSystemService.class);
    private final DefaultApplicationAccessDecisionService service = new DefaultApplicationAccessDecisionService(
            instanceRepository, accessRepository, userDirectory, organizationDirectory,
            evaluationService, permissionSystemService);

    private final DepartmentIdentity rootChild = new DepartmentIdentity(100L, "D001", "研发部", 0L, false);
    private final DepartmentIdentity child = new DepartmentIdentity(101L, "D101", "研发一组", 100L, false);

    private ApplicationPluginInstanceBo instance(String id, Long systemId) {
        ApplicationPluginInstanceBo instance = new ApplicationPluginInstanceBo();
        instance.setApplicationPluginInstanceId(id);
        instance.setApplicationPluginId("oidc");
        instance.setApplicationPluginInstanceKey(id);
        instance.setName(id);
        instance.setEnabled(true);
        instance.setSystemId(systemId);
        return instance;
    }

    private ApplicationAccessGrantBo row(String instanceId, String subject) {
        ApplicationAccessGrantBo grant = new ApplicationAccessGrantBo();
        grant.setApplicationPluginInstanceId(instanceId);
        grant.setSubject(subject);
        return grant;
    }

    /** 桩批量实例查询：请求集合给定时返回其中已登记的实例（未登记视为不存在）。 */
    private void stubInstances(ApplicationPluginInstanceBo... instances) {
        when(instanceRepository.findByApplicationPluginInstanceIdsIncludingDisabled(anyCollection()))
                .thenAnswer(invocation -> {
                    java.util.Collection<String> ids = invocation.getArgument(0);
                    return java.util.Arrays.stream(instances)
                            .filter(candidate -> ids.contains(candidate.getApplicationPluginInstanceId()))
                            .toList();
                });
    }

    /** 桩批量准入行查询：请求集合给定时返回其中已登记的行（保持登记顺序即同实例内表达式序）。 */
    private void stubRows(ApplicationAccessGrantBo... rows) {
        when(accessRepository.listByInstanceIds(anyCollection()))
                .thenAnswer(invocation -> {
                    java.util.Collection<String> ids = invocation.getArgument(0);
                    return java.util.Arrays.stream(rows)
                            .filter(candidate -> ids.contains(candidate.getApplicationPluginInstanceId()))
                            .toList();
                });
    }

    @BeforeEach
    void stubUserInChildDeptAndSystems() {
        when(userDirectory.findByEmployeeNo("E0001")).thenReturn(Optional.of(
                new UserView(10L, "E0001", "user1", "User One", null, null, true, false, false, null)));
        when(organizationDirectory.listUserDepartments(10L)).thenReturn(List.of(child));
        when(organizationDirectory.listAncestors(101L)).thenReturn(List.of(rootChild));
        when(permissionSystemService.findBuiltin())
                .thenReturn(new PermissionSystemView(70001L, "identity-hub", "内置", null, true, true, 1, 1));
        when(permissionSystemService.get(5L))
                .thenReturn(new PermissionSystemView(5L, "hr", "人力资源", null, false, true, 1, 1));
        stubInstances(instance("corp-app", 5L));
    }

    @Test
    void zeroRowsFailsClosed() {
        stubRows();

        assertThat(service.canAccess("corp-app", "E0001")).isFalse();
    }

    @Test
    void disabledInstanceFailsClosedEvenWithMatchingRow() {
        ApplicationPluginInstanceBo disabled = instance("corp-app", 5L);
        disabled.setEnabled(false);
        stubInstances(disabled);
        stubRows(row("corp-app", "USER:E0001"));

        assertThat(service.canAccess("corp-app", "E0001")).isFalse();
    }

    @Test
    void userRowMatchesOnlySameEmployee() {
        stubRows(row("corp-app", "USER:E0001"));

        assertThat(service.canAccess("corp-app", "E0001")).isTrue();

        stubRows(row("corp-app", "USER:E0002"));
        assertThat(service.canAccess("corp-app", "E0001")).isFalse();
    }

    @Test
    void deptRowRequiresDirectDepartment() {
        stubRows(row("corp-app", "DEPT:D101"));
        assertThat(service.canAccess("corp-app", "E0001")).isTrue();

        stubRows(row("corp-app", "DEPT:D001"));
        assertThat(service.canAccess("corp-app", "E0001")).isFalse();
    }

    @Test
    void relationDeptRowMatchesAncestor() {
        stubRows(row("corp-app", "RELATIONDEPT:D001"));

        assertThat(service.canAccess("corp-app", "E0001")).isTrue();
    }

    @Test
    void roleRowRequiresBoundSystemSubjects() {
        stubRows(row("corp-app", "ROLE:hr:admin"));
        when(evaluationService.listSubjects(5L, "E0001")).thenReturn(List.of("USER:E0001", "ROLE:hr:admin"));

        assertThat(service.canAccess("corp-app", "E0001")).isTrue();

        // 系统禁用时装载为空集，角色行失效关闭。
        when(evaluationService.listSubjects(5L, "E0001")).thenReturn(List.of());
        assertThat(service.canAccess("corp-app", "E0001")).isFalse();
    }

    @Test
    void deptRoleRowRequiresBothDepartmentAndRole() {
        stubRows(row("corp-app", "DEPT_ROLE:D001:hr:admin"));
        when(evaluationService.listSubjects(5L, "E0001")).thenReturn(List.of("DEPT_ROLE:D101:hr:admin"));

        assertThat(service.canAccess("corp-app", "E0001")).isFalse();

        stubRows(row("corp-app", "DEPT_ROLE:D101:hr:admin"));
        assertThat(service.canAccess("corp-app", "E0001")).isTrue();
    }

    @Test
    void archivedUserMatchesNothing() {
        when(userDirectory.findByEmployeeNo("E0001")).thenReturn(Optional.of(
                new UserView(10L, "E0001", "user1", "User One", null, null, true, false, true, null)));
        stubRows(row("corp-app", "USER:E0001"));

        assertThat(service.canAccess("corp-app", "E0001")).isFalse();
    }

    @Test
    void adminAppAdmitsByConfiguredRoleRows() {
        stubInstances(instance("identity-hub-admin", null));
        stubRows(row("identity-hub-admin", "ROLE:identity-hub:platform-admin"));
        when(evaluationService.listSubjects(70001L, "E0001"))
                .thenReturn(List.of("ROLE:identity-hub:platform-admin"));

        assertThat(service.canAccess("identity-hub-admin", "E0001")).isTrue();

        // 集合外角色不放行：仅有其他内置角色主体时拒绝。
        when(evaluationService.listSubjects(70001L, "E0001")).thenReturn(List.of("USER:E0001"));
        assertThat(service.canAccess("identity-hub-admin", "E0001")).isFalse();

        // 自定义准入角色行：持有该角色即可进入（分级准入层）。
        stubRows(row("identity-hub-admin", "ROLE:identity-hub:auditor"));
        when(evaluationService.listSubjects(70001L, "E0001"))
                .thenReturn(List.of("ROLE:identity-hub:auditor"));
        assertThat(service.canAccess("identity-hub-admin", "E0001")).isTrue();

        // 无准入行失败关闭。
        stubRows();
        assertThat(service.canAccess("identity-hub-admin", "E0001")).isFalse();
    }

    @Test
    void portalAppAllowsAnyAuthenticatedUser() {
        stubInstances(instance("identity-hub-portal", null));

        assertThat(service.canAccess("identity-hub-portal", "E0001")).isTrue();
    }

    @Test
    void platformAdminIsNotExemptFromOrdinaryApps() {
        stubRows();
        when(evaluationService.listSubjects(70001L, "E0001"))
                .thenReturn(List.of("ROLE:identity-hub:platform-admin"));

        assertThat(service.canAccess("corp-app", "E0001")).isFalse();
    }

    @Test
    void roleRowSubjectLoadingFailureDegradesToDenied() {
        stubRows(row("corp-app", "ROLE:hr:admin"));
        when(evaluationService.listSubjects(5L, "E0001")).thenThrow(new com.cu.identityhub.host.permission.PermissionException(
                com.cu.identityhub.host.permission.PermissionSystemErrors.PERMISSION_SYSTEM_NOT_FOUND,
                "systemId", "systemId: NOT_FOUND"));

        // 装载失败降级空集失败关闭，不把权限域异常泄漏出应用准入判定口。
        assertThat(service.canAccess("corp-app", "E0001")).isFalse();
        assertThat(service.evaluateAll(List.of("corp-app"), "E0001"))
                .containsEntry("corp-app", false);
    }

    @Test
    void builtinSystemMissingDegradesAdminAdmissionToDenied() {
        when(permissionSystemService.findBuiltin())
                .thenThrow(new IllegalStateException("Built-in permission system is missing"));
        stubInstances(instance("identity-hub-admin", null));
        stubRows(row("identity-hub-admin", "ROLE:identity-hub:platform-admin"));

        // 内置系统缺失按失败关闭处理（findBuiltin 抛 IllegalState），不得冒泡为错误页。
        assertThat(service.canAccess("identity-hub-admin", "E0001")).isFalse();
    }

    @Test
    void evaluateAllGroupsSubjectsBySystem() {
        stubInstances(instance("app-a", 5L), instance("app-b", 5L));
        stubRows(row("app-a", "ROLE:hr:admin"), row("app-b", "USER:E0001"));
        when(evaluationService.listSubjects(5L, "E0001")).thenReturn(List.of("ROLE:hr:admin"));

        assertThat(service.evaluateAll(List.of("app-a", "app-b"), "E0001"))
                .containsEntry("app-a", true)
                .containsEntry("app-b", true);
        verify(evaluationService, times(1)).listSubjects(5L, "E0001");
    }

    @Test
    void evaluateAllLoadsInstancesAndGrantsInOneBatchQueryEach() {
        stubInstances(instance("app-a", 5L), instance("app-b", 5L));
        stubRows(row("app-a", "USER:E0001"), row("app-b", "USER:E0001"));

        assertThat(service.evaluateAll(List.of("app-a", "app-b"), "E0001"))
                .containsEntry("app-a", true)
                .containsEntry("app-b", true);

        // 批量装载各只查一次，且不再走任何逐实例单查。
        verify(instanceRepository, times(1))
                .findByApplicationPluginInstanceIdsIncludingDisabled(anyCollection());
        verify(instanceRepository, never()).findByApplicationPluginInstanceIdIncludingDisabled(anyString());
        verify(accessRepository, times(1)).listByInstanceIds(anyCollection());
        verify(accessRepository, never()).listByInstanceId(anyString());
    }

    @Test
    void evaluateAllWithEmptyIdsShortCircuitsWithoutRepositoryQueries() {
        assertThat(service.evaluateAll(List.of(), "E0001")).isEmpty();

        verify(instanceRepository, never()).findByApplicationPluginInstanceIdsIncludingDisabled(anyCollection());
        verify(accessRepository, never()).listByInstanceIds(anyCollection());
        verify(userDirectory, never()).findByEmployeeNo(anyString());
    }

    @Test
    void builtinSubjectsLoadedOnlyWhenAdminRequested() {
        stubRows(row("corp-app", "USER:E0001"));

        // 普通应用判定不装载内置主体：不查内置系统、不取其主体。
        assertThat(service.canAccess("corp-app", "E0001")).isTrue();
        verify(permissionSystemService, never()).findBuiltin();
        verify(evaluationService, never()).listSubjects(70001L, "E0001");

        // 请求含管理端实例时才装载：内置系统查一次且主体按工号取一次。
        stubInstances(instance("identity-hub-admin", null));
        stubRows(row("identity-hub-admin", "ROLE:identity-hub:platform-admin"));
        when(evaluationService.listSubjects(70001L, "E0001"))
                .thenReturn(List.of("ROLE:identity-hub:platform-admin"));
        assertThat(service.canAccess("identity-hub-admin", "E0001")).isTrue();
        verify(permissionSystemService, times(1)).findBuiltin();
        verify(evaluationService, times(1)).listSubjects(70001L, "E0001");
    }
}
