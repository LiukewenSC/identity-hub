package com.cu.identityhub.host.application.internal.service;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.application.AddApplicationAccessGrantCommand;
import com.cu.identityhub.host.application.ApplicationAccessGrantService;
import com.cu.identityhub.host.application.domain.ApplicationAccessGrantBo;
import com.cu.identityhub.host.application.domain.ApplicationAccessSubjectType;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.application.domain.SystemApplicationIds;
import com.cu.identityhub.host.application.error.ApplicationInstanceErrors;
import com.cu.identityhub.host.application.internal.repository.ApplicationAccessGrantRepository;
import com.cu.identityhub.host.application.internal.repository.ApplicationPluginInstanceRepository;
import com.cu.identityhub.host.permission.AuthzCode;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.permission.RoleService;
import com.cu.identityhub.host.permission.RoleView;
import com.cu.identityhub.host.userdirectory.DepartmentIdentity;
import com.cu.identityhub.host.userdirectory.OrganizationDirectory;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import java.util.List;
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
        if (SystemApplicationIds.PORTAL.equals(instance.getApplicationPluginInstanceId())) {
            throw new BusinessException(ApplicationInstanceErrors.SYSTEM_APPLICATION_PROTECTED,
                    "applicationPluginInstanceId: SYSTEM_PROTECTED");
        }
        if (command == null || command.subjectType() == null) {
            throw subjectUnavailable("subjectType", "REQUIRED");
        }
        boolean adminApp = SystemApplicationIds.ADMIN.equals(instance.getApplicationPluginInstanceId());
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
        accessRepository.insert(grant);
        return grant;
    }

    @Override
    @Transactional
    public void delete(String applicationPluginInstanceId, long grantId) {
        ApplicationPluginInstanceBo instance = loadInstance(applicationPluginInstanceId);
        if (SystemApplicationIds.PORTAL.equals(instance.getApplicationPluginInstanceId())) {
            throw new BusinessException(ApplicationInstanceErrors.SYSTEM_APPLICATION_PROTECTED,
                    "applicationPluginInstanceId: SYSTEM_PROTECTED");
        }
        // 管理端防锁死：平台管理员准入行不可删（其角色本身亦受 PlatformAdminProtection 保护），
        // 且至少保留一行准入角色行（删最后一行拒绝）。
        if (SystemApplicationIds.ADMIN.equals(instance.getApplicationPluginInstanceId())) {
            requireDeletableAdminRow(instance.getApplicationPluginInstanceId(), grantId);
        }
        if (SystemApplicationIds.ADMIN.equals(instance.getApplicationPluginInstanceId())
                && accessRepository.countRoleRowsByInstanceId(instance.getApplicationPluginInstanceId()) <= 1) {
            throw new BusinessException(ApplicationInstanceErrors.APPLICATION_ACCESS_LAST_ROLE_PROTECTED,
                    "subject: LAST_ROLE_ROW_PROTECTED");
        }
        accessRepository.deleteById(instance.getApplicationPluginInstanceId(), grantId);
    }

    /**
     * 管理端删除守卫：目标行是平台管理员默认准入行（ROLE:identity-hub:platform-admin）时拒绝。
     * 角色 code 与 PlatformAdminProtection.PLATFORM_ADMIN_ROLE_CODE 同源（种子角色），此处按字符串常量比对。
     */
    private void requireDeletableAdminRow(String instanceId, long grantId) {
        boolean platformRow = accessRepository.listByInstanceId(instanceId).stream()
                .filter(row -> row.getId() != null && row.getId() == grantId)
                .anyMatch(row -> row.getSubject() != null
                        && row.getSubject().startsWith("ROLE:")
                        && row.getSubject().endsWith(":platform-admin"));
        if (platformRow) {
            throw new BusinessException(ApplicationInstanceErrors.APPLICATION_ACCESS_LAST_ROLE_PROTECTED,
                    "subject: PLATFORM_ADMIN_ROW_PROTECTED");
        }
    }

    /** 按类型建构主体表达式：服务端解析稳定 code，客户端不提交裸字符串。 */
    private String buildSubject(ApplicationPluginInstanceBo instance, AddApplicationAccessGrantCommand command,
                                boolean adminApp) {
        return switch (command.subjectType()) {
            case USER -> "USER:" + requireUser(command.userId()).getEmployeeNo();
            case DEPT -> "DEPT:" + requireDepartment(command.deptId()).deptCode();
            case RELATIONDEPT -> "RELATIONDEPT:" + requireDepartment(command.deptId()).deptCode();
            case ROLE -> {
                PermissionSystemView system = roleSystem(instance, adminApp);
                RoleView role = requireRole(system, command.roleId());
                yield "ROLE:" + system.code() + ":" + role.code();
            }
            case DEPT_ROLE -> {
                DepartmentIdentity dept = requireDepartment(command.deptId());
                PermissionSystemView system = roleSystem(instance, adminApp);
                RoleView role = requireRole(system, command.roleId());
                yield "DEPT_ROLE:" + dept.deptCode() + ":" + system.code() + ":" + role.code();
            }
        };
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
        AuthzCode.requireValid(user.getEmployeeNo(), "subject.user");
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
        AuthzCode.requireValid(dept.deptCode(), "subject.dept");
        return dept;
    }

    /**
     * 解析角色所属系统：管理端应用恒用内置系统（其实例行未绑定普通系统）；
     * 普通应用须已绑定权限系统，未绑定时拒绝角色型准入。
     */
    private PermissionSystemView roleSystem(ApplicationPluginInstanceBo instance, boolean adminApp) {
        if (adminApp) {
            return permissionSystemService.findBuiltin();
        }
        if (instance.getSystemId() == null) {
            throw subjectUnavailable("subject.role", "SYSTEM_NOT_BOUND");
        }
        return permissionSystemService.get(instance.getSystemId());
    }

    /** 解析角色：须属于目标系统且启用（roleService.get 校验系统归属）。 */
    private RoleView requireRole(PermissionSystemView system, Long roleId) {
        if (roleId == null) {
            throw subjectUnavailable("roleId", "REQUIRED");
        }
        RoleView role = roleService.get(system.id(), roleId);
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
