package com.cu.identityhub.host.application.internal.service;

import com.cu.identityhub.host.application.ApplicationAccessDecisionService;
import com.cu.identityhub.host.application.domain.ApplicationAccessGrantBo;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.application.domain.SystemApplicationConstant;
import com.cu.identityhub.host.application.internal.repository.ApplicationAccessGrantRepository;
import com.cu.identityhub.host.application.internal.repository.ApplicationPluginInstanceRepository;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionEvaluationService;
import com.cu.identityhub.host.permission.PermissionSubject;
import com.cu.identityhub.host.permission.PermissionSubjectCodec;
import com.cu.identityhub.host.permission.PermissionSubjectType;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.userdirectory.DepartmentIdentity;
import com.cu.identityhub.host.userdirectory.OrganizationDirectory;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
/**
 * 应用准入判定实现：用户/部门型直比目录事实，角色型与权限域装载主体同格式直接比对。
 *
 * <p>系统应用特判：管理端应用按其 ROLE 型准入行集合判定（种子默认 platform-admin），
 * 用户端应用任意已认证用户可进入；普通应用按准入行判定，管理员角色不豁免。
 * 失败关闭：用户无效、无行命中或数据损坏行均不放行。</p>
 *
 * @author kewen
 * @since 2026-12-11
 */
public class DefaultApplicationAccessDecisionService implements ApplicationAccessDecisionService {

    /** 应用实例仓储。 */
    private final ApplicationPluginInstanceRepository instanceRepository;

    /** 准入行仓储。 */
    private final ApplicationAccessGrantRepository accessRepository;

    /** 用户只读目录。 */
    private final UserDirectory userDirectory;

    /** 组织机构只读目录。 */
    private final OrganizationDirectory organizationDirectory;

    /** 权限判定服务（主体装载与系统状态）。 */
    private final PermissionEvaluationService evaluationService;

    /** 权限系统服务（内置系统解析与系统 code）。 */
    private final PermissionSystemService permissionSystemService;

    public DefaultApplicationAccessDecisionService(ApplicationPluginInstanceRepository instanceRepository,
                                                   ApplicationAccessGrantRepository accessRepository,
                                                   UserDirectory userDirectory,
                                                   OrganizationDirectory organizationDirectory,
                                                   PermissionEvaluationService evaluationService,
                                                   PermissionSystemService permissionSystemService) {
        this.instanceRepository = instanceRepository;
        this.accessRepository = accessRepository;
        this.userDirectory = userDirectory;
        this.organizationDirectory = organizationDirectory;
        this.evaluationService = evaluationService;
        this.permissionSystemService = permissionSystemService;
    }

    @Override
    public boolean canAccess(String applicationPluginInstanceId, String employeeNo) {
        // 单应用判定复用批量路径（已认证身份由登录态保证，此处统一过用户有效性）。
        return Boolean.TRUE.equals(evaluateAll(List.of(applicationPluginInstanceId), employeeNo)
                .get(applicationPluginInstanceId));
    }

    @Override
    public Map<String, Boolean> evaluateAll(List<String> applicationPluginInstanceIds, String employeeNo) {
        Map<String, Boolean> result = new LinkedHashMap<>();
        if (applicationPluginInstanceIds == null || applicationPluginInstanceIds.isEmpty()) {
            return result;
        }
        for (String instanceId : applicationPluginInstanceIds) {
            result.put(instanceId, false);
        }
        if (employeeNo == null || employeeNo.isBlank()) {
            return result;
        }
        UserView user = userDirectory.findByEmployeeNo(employeeNo).orElse(null);
        // 与权限域装载同语义：不存在、归档、禁用、锁定用户无任何主体，全部不放行。
        if (user == null || user.isArchived() || !user.isEnabled() || user.isLocked()) {
            return result;
        }

        List<DepartmentIdentity> departments = organizationDirectory.listUserDepartments(user.getId());
        Set<String> directDeptCodes = new HashSet<>();
        Set<String> ancestorDeptCodes = new HashSet<>();
        for (DepartmentIdentity dept : departments) {
            directDeptCodes.add(dept.deptCode());
            for (DepartmentIdentity ancestor : organizationDirectory.listAncestors(dept.id())) {
                ancestorDeptCodes.add(ancestor.deptCode());
            }
        }

        Map<Long, Set<String>> subjectsBySystem = new HashMap<>();
        Map<Long, String> systemCodeById = new HashMap<>();
        Set<String> builtinSubjects = Set.of();
        String builtinCode = null;
        // 内置主体懒装载：仅请求含管理端实例时才需要内置系统与权限主体，普通应用/门户判定不得为此多付一次装载。
        if (applicationPluginInstanceIds.contains(SystemApplicationConstant.ADMIN)) {
            try {
                PermissionSystemView builtin = permissionSystemService.findBuiltin();
                builtinCode = builtin.code();
                builtinSubjects = new HashSet<>(evaluationService.listSubjects(builtin.id(), employeeNo));
            } catch (PermissionException | IllegalStateException e) {
                // 内置系统缺失/损坏时管理端准入失败关闭，普通应用判定不受影响；
                // findBuiltin 缺失时抛 IllegalStateException 而非 PermissionException，同样不得泄漏出判定口。
                builtinSubjects = Set.of();
            }
        }

        // 批量装载：实例一次 IN 查询（含禁用，禁用由 decide 统一拒绝）、准入行一次 IN 查询后内存分组，
        // 避免逐实例单查的 N+1；分组后逐实例判定语义与批量前完全一致。
        Map<String, ApplicationPluginInstanceBo> instancesById = new HashMap<>();
        List<ApplicationPluginInstanceBo> instances = instanceRepository
                .findByApplicationPluginInstanceIdsIncludingDisabled(applicationPluginInstanceIds);
        if (instances != null) {
            for (ApplicationPluginInstanceBo instance : instances) {
                instancesById.put(instance.getApplicationPluginInstanceId(), instance);
            }
        }
        Map<String, List<ApplicationAccessGrantBo>> grantsByInstanceId = new HashMap<>();
        List<ApplicationAccessGrantBo> grants = accessRepository.listByInstanceIds(applicationPluginInstanceIds);
        if (grants != null) {
            for (ApplicationAccessGrantBo grant : grants) {
                grantsByInstanceId.computeIfAbsent(grant.getApplicationPluginInstanceId(),
                        key -> new ArrayList<>()).add(grant);
            }
        }

        for (String instanceId : applicationPluginInstanceIds) {
            ApplicationPluginInstanceBo instance = instancesById.get(instanceId);
            if (instance == null) {
                continue;
            }
            result.put(instanceId, decide(instance, employeeNo, directDeptCodes, ancestorDeptCodes,
                    subjectsBySystem, systemCodeById, builtinSubjects, builtinCode,
                    grantsByInstanceId.getOrDefault(instanceId, List.of())));
        }
        return result;
    }

    /** 单应用判定：系统应用特判先行，普通应用逐行求交（准入行为批量装载后分组传入的行）。 */
    private boolean decide(ApplicationPluginInstanceBo instance, String employeeNo,
                           Set<String> directDeptCodes, Set<String> ancestorDeptCodes,
                           Map<Long, Set<String>> subjectsBySystem, Map<Long, String> systemCodeById,
                           Set<String> builtinSubjects, String builtinCode,
                           List<ApplicationAccessGrantBo> grants) {
        // 已禁用实例一律不放行：决策结果会被门户与登录链直接消费，本服务不依赖调用方另行过滤。
        if (!instance.isEnabled()) {
            return false;
        }
        String instanceId = instance.getApplicationPluginInstanceId();
        if (SystemApplicationConstant.PORTAL.equals(instanceId)) {
            return true;
        }
        if (SystemApplicationConstant.ADMIN.equals(instanceId)) {
            return adminAdmitted(employeeNo, builtinSubjects, builtinCode, grants);
        }
        for (var grant : grants) {
            if (matches(grant.getSubject(), instance, employeeNo, directDeptCodes, ancestorDeptCodes,
                    subjectsBySystem, systemCodeById)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 管理端准入：命中任一 ROLE 型准入行（系统为内置）即放行。
     * 种子默认行 ROLE:identity-hub:platform-admin 使缺省行为与写死 platform-admin 一致；
     * 行数由授予侧守卫保证至少一行，此处无行仍失败关闭。
     */
    private boolean adminAdmitted(String employeeNo, Set<String> builtinSubjects, String builtinCode,
                                  List<ApplicationAccessGrantBo> grants) {
        if (builtinCode == null) {
            return false;
        }
        for (var grant : grants) {
            String subjectText = grant.getSubject();
            try {
                PermissionSubject subject = PermissionSubjectCodec.parse(subjectText);
                if (subject.type() == PermissionSubjectType.ROLE
                        && builtinCode.equals(subject.systemCode())
                        && builtinSubjects.contains(subjectText)) {
                    return true;
                }
            } catch (PermissionException e) {
                // 损坏行不命中，继续下一行。
            }
        }
        return false;
    }

    /** 单行准入命中判断：解析失败（损坏行）按不命中处理，失败关闭且不阻断其他行。 */
    private boolean matches(String subjectText, ApplicationPluginInstanceBo instance, String employeeNo,
                            Set<String> directDeptCodes, Set<String> ancestorDeptCodes,
                            Map<Long, Set<String>> subjectsBySystem, Map<Long, String> systemCodeById) {
        PermissionSubject subject;
        try {
            subject = PermissionSubjectCodec.parse(subjectText);
        } catch (PermissionException e) {
            return false;
        }
        return switch (subject.type()) {
            case USER -> subject.codes().get(0).equals(employeeNo);
            case DEPT -> directDeptCodes.contains(subject.codes().get(0));
            case RELATIONDEPT -> ancestorDeptCodes.contains(subject.codes().get(0));
            case ROLE -> roleMatches(subject, instance, employeeNo, subjectsBySystem, systemCodeById)
                    && subjectsBySystem.get(instance.getSystemId()).contains(subjectText);
            case DEPT_ROLE -> directDeptCodes.contains(subject.codes().get(0))
                    && roleMatches(subject, instance, employeeNo, subjectsBySystem, systemCodeById)
                    && subjectsBySystem.get(instance.getSystemId()).contains(subjectText);
        };
    }

    /** 角色型行前置条件：应用已绑定、行内系统等于绑定系统，并按系统分组装载主体（懒加载缓存）。 */
    private boolean roleMatches(PermissionSubject subject, ApplicationPluginInstanceBo instance, String employeeNo,
                                Map<Long, Set<String>> subjectsBySystem, Map<Long, String> systemCodeById) {
        Long systemId = instance.getSystemId();
        if (systemId == null || subject.systemCode() == null) {
            return false;
        }
        String boundCode = systemCodeById.computeIfAbsent(systemId, id -> {
            try {
                return permissionSystemService.get(id).code();
            } catch (PermissionException e) {
                return null;
            }
        });
        if (boundCode == null || !boundCode.equals(subject.systemCode())) {
            return false;
        }
        subjectsBySystem.computeIfAbsent(systemId, id -> {
            try {
                return new HashSet<>(evaluationService.listSubjects(id, employeeNo));
            } catch (PermissionException e) {
                // 装载失败（系统已删/主体损坏等）降级为空集失败关闭，不把权限域异常泄漏出本域判定口。
                return new HashSet<>();
            }
        });
        return true;
    }
}
