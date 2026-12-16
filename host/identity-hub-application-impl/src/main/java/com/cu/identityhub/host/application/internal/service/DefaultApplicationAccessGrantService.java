package com.cu.identityhub.host.application.internal.service;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.application.AddApplicationAccessGrantCommand;
import com.cu.identityhub.host.application.ApplicationAccessGrantService;
import com.cu.identityhub.host.application.domain.ApplicationAccessGrantBo;
import com.cu.identityhub.host.application.domain.ApplicationAccessSubjectType;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.application.domain.SystemApplicationConstant;
import com.cu.identityhub.host.application.error.ApplicationInstanceErrors;
import com.cu.identityhub.host.application.internal.repository.ApplicationAccessGrantRepository;
import com.cu.identityhub.host.application.internal.repository.ApplicationPluginInstanceRepository;
import com.cu.identityhub.host.permission.AuthzCode;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSubject;
import com.cu.identityhub.host.permission.PermissionSubjectCodec;
import com.cu.identityhub.host.permission.PermissionSubjectType;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.permission.RoleService;
import com.cu.identityhub.host.permission.RoleView;
import com.cu.identityhub.host.userdirectory.DepartmentIdentity;
import com.cu.identityhub.host.userdirectory.OrganizationDirectory;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;

/**
 * 应用准入维护服务实现：按引用主键解析稳定 code 建构主体表达式并校验存在性与可用性。
 *
 * @author kewen
 * @since 2026-12-11
 */
public class DefaultApplicationAccessGrantService implements ApplicationAccessGrantService {

    /** 应用实例仓储。 */
    private final ApplicationPluginInstanceRepository instanceRepository;

    /** 准入行仓储。 */
    private final ApplicationAccessGrantRepository accessRepository;

    /** 用户只读目录。 */
    private final UserDirectory userDirectory;

    /** 组织机构只读目录。 */
    private final OrganizationDirectory organizationDirectory;

    /** 权限系统服务。 */
    private final PermissionSystemService permissionSystemService;

    /** 角色服务。 */
    private final RoleService roleService;

    public DefaultApplicationAccessGrantService(ApplicationPluginInstanceRepository instanceRepository,
                                                ApplicationAccessGrantRepository accessRepository,
                                                UserDirectory userDirectory,
                                                OrganizationDirectory organizationDirectory,
                                                PermissionSystemService permissionSystemService,
                                                RoleService roleService) {
        this.instanceRepository = instanceRepository;
        this.accessRepository = accessRepository;
        this.userDirectory = userDirectory;
        this.organizationDirectory = organizationDirectory;
        this.permissionSystemService = permissionSystemService;
        this.roleService = roleService;
    }

    @Override
    public List<ApplicationAccessGrantBo> list(String applicationPluginInstanceId) {
        loadInstance(applicationPluginInstanceId);
        return accessRepository.listByInstanceId(applicationPluginInstanceId);
    }

    @Override
    @Transactional
    public ApplicationAccessGrantBo add(String applicationPluginInstanceId, AddApplicationAccessGrantCommand command) {
        ApplicationPluginInstanceBo instance = loadInstance(applicationPluginInstanceId);
        // 用户端系统应用准入固定（任意已认证），不维护准入行；管理端应用仅放开 ROLE 型（见下）。
        if (SystemApplicationConstant.PORTAL.equals(instance.getApplicationPluginInstanceId())) {
            throw new BusinessException(ApplicationInstanceErrors.SYSTEM_APPLICATION_PROTECTED,
                    "applicationPluginInstanceId: SYSTEM_PROTECTED");
        }
        if (command == null || command.subjectType() == null) {
            throw subjectUnavailable("subjectType", "REQUIRED");
        }
        boolean adminApp = SystemApplicationConstant.ADMIN.equals(instance.getApplicationPluginInstanceId());
        if (adminApp && command.subjectType() != ApplicationAccessSubjectType.ROLE) {
            throw subjectUnavailable("subjectType", "ADMIN_ROLE_ONLY");
        }
        String subject = buildSubject(instance, command, adminApp);
        if (accessRepository.existsByInstanceIdAndSubject(instance.getApplicationPluginInstanceId(), subject)) {
            throw new BusinessException(ApplicationInstanceErrors.APPLICATION_ACCESS_GRANT_ALREADY_EXISTS,
                    "subject: ALREADY_EXISTS");
        }
        // 写时校验表达式可反解析（同一语法一套解析器），防建构结果漂移。
        ApplicationAccessGrantBo grant = new ApplicationAccessGrantBo();
        grant.setApplicationPluginInstanceId(instance.getApplicationPluginInstanceId());
        grant.setSubject(subject);
        try {
            accessRepository.insert(grant);
        } catch (DuplicateKeyException e) {
            // 先查后插存在竞态窗口，并发重复提交由唯一键兜底，统一映射为既有已存在业务错误而非 500。
            throw new BusinessException(ApplicationInstanceErrors.APPLICATION_ACCESS_GRANT_ALREADY_EXISTS,
                    "subject: ALREADY_EXISTS");
        }
        return grant;
    }

    @Override
    @Transactional
    public void delete(String applicationPluginInstanceId, long grantId) {
        // 先锁实例行再做计数读：锁是事务内第一条读（当前读），等待期间获得的快照在锁后建立，
        // 并发删最后两行时后到事务只能在前事务提交后计数，不会双双读到 2 而删光。
        if (applicationPluginInstanceId == null || applicationPluginInstanceId.isBlank()) {
            throw new BusinessException(ApplicationInstanceErrors.APPLICATION_PLUGIN_INSTANCE_NOT_FOUND);
        }
        instanceRepository.lockInstanceRow(applicationPluginInstanceId);
        ApplicationPluginInstanceBo instance = loadInstance(applicationPluginInstanceId);
        if (SystemApplicationConstant.PORTAL.equals(instance.getApplicationPluginInstanceId())) {
            throw new BusinessException(ApplicationInstanceErrors.SYSTEM_APPLICATION_PROTECTED,
                    "applicationPluginInstanceId: SYSTEM_PROTECTED");
        }
        // 管理端防锁死：平台管理员准入行不可删（其角色本身亦受 PlatformAdminProtection 保护），
        // 且至少保留一行准入角色行（删最后一行拒绝）。
        if (SystemApplicationConstant.ADMIN.equals(instance.getApplicationPluginInstanceId())) {
            requireDeletableAdminRow(instance.getApplicationPluginInstanceId(), grantId);
        }
        if (SystemApplicationConstant.ADMIN.equals(instance.getApplicationPluginInstanceId())
                && accessRepository.countRoleRowsByInstanceId(instance.getApplicationPluginInstanceId()) <= 1) {
            throw new BusinessException(ApplicationInstanceErrors.APPLICATION_ACCESS_LAST_ROLE_PROTECTED,
                    "subject: LAST_ROLE_ROW_PROTECTED");
        }
        accessRepository.deleteById(instance.getApplicationPluginInstanceId(), grantId);
    }

    /**
     * 管理端删除守卫：目标行是平台管理员默认准入行时拒绝。
     * 按解析后的结构字段比对（类型 + 系统 code + 角色 code 常量），不做字符串前后缀匹配。
     */
    private void requireDeletableAdminRow(String instanceId, long grantId) {
        boolean platformRow = accessRepository.listByInstanceId(instanceId).stream()
                .filter(row -> row.getId() != null && row.getId() == grantId)
                .anyMatch(row -> isPlatformAdminRow(row.getSubject()));
        if (platformRow) {
            throw new BusinessException(ApplicationInstanceErrors.APPLICATION_ACCESS_LAST_ROLE_PROTECTED,
                    "subject: PLATFORM_ADMIN_ROW_PROTECTED");
        }
    }

    /** 判断表达式是否为内置系统平台管理员默认准入行（解析失败视为非目标行）。 */
    private boolean isPlatformAdminRow(String subjectText) {
        if (subjectText == null) {
            return false;
        }
        try {
            PermissionSubject subject = PermissionSubjectCodec.parse(subjectText);
            return subject.type() == PermissionSubjectType.ROLE
                    && SystemApplicationConstant.BUILTIN_PERMISSION_SYSTEM_CODE.equals(subject.systemCode())
                    && SystemApplicationConstant.PLATFORM_ADMIN_ROLE_CODE.equals(subject.codes().get(0));
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** 按类型建构主体表达式：服务端解析稳定 code 并经编解码器格式化，客户端不提交裸字符串。 */
    private String buildSubject(ApplicationPluginInstanceBo instance, AddApplicationAccessGrantCommand command,
                                boolean adminApp) {
        return switch (command.subjectType()) {
            case USER -> formatSubject(null, PermissionSubjectType.USER, requireUser(command.userId()).getEmployeeNo());
            case DEPT -> formatSubject(null, PermissionSubjectType.DEPT, requireDepartment(command.deptId()).deptCode());
            case RELATIONDEPT -> formatSubject(null, PermissionSubjectType.RELATIONDEPT,
                    requireDepartment(command.deptId()).deptCode());
            case ROLE -> {
                PermissionSystemView system = roleSystem(instance, adminApp);
                RoleView role = requireRole(system, command.roleId());
                yield formatSubject(system.code(), PermissionSubjectType.ROLE, role.code());
            }
            case DEPT_ROLE -> {
                DepartmentIdentity dept = requireDepartment(command.deptId());
                PermissionSystemView system = roleSystem(instance, adminApp);
                RoleView role = requireRole(system, command.roleId());
                yield formatSubject(system.code(), PermissionSubjectType.DEPT_ROLE, dept.deptCode(), role.code());
            }
        };
    }

    /**
     * 经标准编解码器格式化主体（类型打头），禁止手工拼串。
     * 编解码器抛出的权限域异常在本域边界翻译为本域业务异常，不向调用方泄漏权限域异常类型。
     */
    private static String formatSubject(String systemCode, PermissionSubjectType type, String... codes) {
        try {
            return PermissionSubjectCodec.format(new PermissionSubject(systemCode, type, List.of(codes)));
        } catch (PermissionException e) {
            throw new BusinessException(ApplicationInstanceErrors.APPLICATION_ACCESS_SUBJECT_UNAVAILABLE,
                    "subject: INVALID_CODE");
        }
    }

    /** 解析用户：须存在且未归档（锁定/禁用用户写入行仍允许，判定阶段不命中）。 */
    private UserView requireUser(Long userId) {
        if (userId == null) {
            throw subjectUnavailable("userId", "REQUIRED");
        }
        UserView user = userDirectory.findById(userId)
                .orElseThrow(() -> subjectUnavailable("subject.user", "NOT_FOUND"));
        if (user.isArchived()) {
            throw subjectUnavailable("subject.user", "ARCHIVED");
        }
        // 工号进主体表达式须合语法；用本域校验翻译而非直调权限域 requireValid，避免 PermissionException 泄漏。
        if (!AuthzCode.isValid(user.getEmployeeNo())) {
            throw subjectUnavailable("subject.user", "INVALID_CODE");
        }
        return user;
    }

    /** 解析部门：须存在且未归档。 */
    private DepartmentIdentity requireDepartment(Long deptId) {
        if (deptId == null) {
            throw subjectUnavailable("deptId", "REQUIRED");
        }
        DepartmentIdentity dept = organizationDirectory.findById(deptId)
                .orElseThrow(() -> subjectUnavailable("subject.dept", "NOT_FOUND"));
        if (dept.archived()) {
            throw subjectUnavailable("subject.dept", "ARCHIVED");
        }
        // 部门编码进主体表达式须合语法；同上在本域边界翻译，不泄漏权限域异常。
        if (!AuthzCode.isValid(dept.deptCode())) {
            throw subjectUnavailable("subject.dept", "INVALID_CODE");
        }
        return dept;
    }

    /**
     * 解析角色所属系统：管理端应用恒用内置系统（其实例行未绑定普通系统）；
     * 普通应用须已绑定权限系统，未绑定时拒绝角色型准入。
     */
    private PermissionSystemView roleSystem(ApplicationPluginInstanceBo instance, boolean adminApp) {
        if (!adminApp && instance.getSystemId() == null) {
            throw subjectUnavailable("subject.role", "SYSTEM_NOT_BOUND");
        }
        try {
            return adminApp ? permissionSystemService.findBuiltin()
                    : permissionSystemService.get(instance.getSystemId());
        } catch (PermissionException e) {
            // 绑定系统不存在/已删等权限域失败在本域边界翻译为业务异常，不泄漏权限域异常类型。
            throw subjectUnavailable("subject.role", "SYSTEM_UNAVAILABLE");
        }
    }

    /** 解析角色：须属于目标系统且启用（roleService.get 校验系统归属）。 */
    private RoleView requireRole(PermissionSystemView system, Long roleId) {
        if (roleId == null) {
            throw subjectUnavailable("roleId", "REQUIRED");
        }
        RoleView role;
        try {
            role = roleService.get(system.id(), roleId);
        } catch (PermissionException e) {
            // 跨系统或不存在的角色在本域统一表述为不可用，不泄漏权限域异常类型。
            throw subjectUnavailable("subject.role", "NOT_FOUND");
        }
        if (!role.enabled()) {
            throw subjectUnavailable("subject.role", "DISABLED");
        }
        return role;
    }

    /** 按业务标识加载实例（含禁用），不存在时统一 not found。 */
    private ApplicationPluginInstanceBo loadInstance(String applicationPluginInstanceId) {
        if (applicationPluginInstanceId == null || applicationPluginInstanceId.isBlank()) {
            throw new BusinessException(ApplicationInstanceErrors.APPLICATION_PLUGIN_INSTANCE_NOT_FOUND);
        }
        return instanceRepository.findByApplicationPluginInstanceIdIncludingDisabled(applicationPluginInstanceId)
                .orElseThrow(() -> new BusinessException(
                        ApplicationInstanceErrors.APPLICATION_PLUGIN_INSTANCE_NOT_FOUND));
    }

    private BusinessException subjectUnavailable(String field, String reason) {
        return new BusinessException(ApplicationInstanceErrors.APPLICATION_ACCESS_SUBJECT_UNAVAILABLE,
                field + ": " + reason);
    }
}
