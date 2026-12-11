package com.cu.identityhub.host.permission.internal;

import com.cu.identityhub.host.application.ApplicationAccessReferenceService;
import com.cu.identityhub.host.permission.AuthzCode;
import com.cu.identityhub.host.permission.CreateRoleCommand;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSystemErrors;
import com.cu.identityhub.host.permission.PermissionSubject;
import com.cu.identityhub.host.permission.PermissionSubjectCodec;
import com.cu.identityhub.host.permission.PermissionSubjectType;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.permission.RoleService;
import com.cu.identityhub.host.permission.RoleView;
import com.cu.identityhub.host.permission.UpdateRoleCommand;
import com.cu.identityhub.host.permission.internal.repository.AuthzRepository;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 角色与用户角色管理的默认实现。
 *
 * @author kewen
 * @since 2026-12-10
 */
public class DefaultRoleService implements RoleService {

    /** 授权仓储。 */
    private final AuthzRepository repository;

    /** 用户目录，用于用户存在性和归档状态校验。 */
    private final UserDirectory userDirectory;

    /** 应用准入行引用查询（角色删除守卫跨域检查，只依赖应用 api 层独立端口）。 */
    private final ApplicationAccessReferenceService accessReferenceService;

    /** 内置系统管理员角色 code（种子角色，管理端准入）。 */
    static final String PLATFORM_ADMIN_ROLE_CODE = "platform-admin";

    public DefaultRoleService(AuthzRepository repository, UserDirectory userDirectory,
                              ApplicationAccessReferenceService accessReferenceService) {
        this.repository = repository;
        this.userDirectory = userDirectory;
        this.accessReferenceService = accessReferenceService;
    }

    @Override
    public List<RoleView> list(long systemId) {
        requireSystem(systemId);
        return repository.listRoles(systemId);
    }

    @Override
    public RoleView get(long systemId, long roleId) {
        requireSystem(systemId);
        return repository.findRole(systemId, roleId).orElseThrow(() -> roleNotFound(roleId));
    }

    @Override
    public RoleView create(long systemId, CreateRoleCommand command) {
        requireSystem(systemId);
        if (command == null) {
            throw invalid("request", "REQUIRED");
        }
        String code = AuthzCode.requireValid(command.code(), "code");
        String name = Validation.requireText(command.name(), "name", 128);
        String description = Validation.optionalText(command.description(), "description", 255);
        if (repository.existsRoleCode(systemId, code)) {
            throw new PermissionException(PermissionSystemErrors.ROLE_ALREADY_EXISTS, "code", "code: ALREADY_EXISTS");
        }
        return repository.insertRole(systemId, new CreateRoleCommand(code, name, description));
    }

    @Override
    public RoleView update(long systemId, long roleId, UpdateRoleCommand command) {
        RoleView current = get(systemId, roleId);
        if (command == null) {
            throw invalid("request", "REQUIRED");
        }
        String name = Validation.requireText(command.name(), "name", 128);
        String description = Validation.optionalText(command.description(), "description", 255);
        repository.updateRole(systemId, roleId, name, description, current.enabled());
        return get(systemId, roleId);
    }

    @Override
    public RoleView setEnabled(long systemId, long roleId, boolean enabled) {
        RoleView current = get(systemId, roleId);
        PermissionSystemView system = requireSystem(systemId);
        // 内置系统管理员角色禁止禁用：禁用将使管理端无人可进入（启用操作不受影响）。
        if (!enabled && isProtectedPlatformAdmin(system, current)) {
            throw new PermissionException(PermissionSystemErrors.BUILTIN_ADMIN_ROLE_PROTECTED,
                    "roleId", "roleId: BUILTIN_ADMIN_PROTECTED");
        }
        repository.updateRole(systemId, roleId, current.name(), current.description(), enabled);
        return get(systemId, roleId);
    }

    @Override
    @Transactional
    public void delete(long systemId, long roleId) {
        RoleView role = get(systemId, roleId);
        PermissionSystemView system = requireSystem(systemId);
        if (isProtectedPlatformAdmin(system, role)) {
            throw new PermissionException(PermissionSystemErrors.BUILTIN_ADMIN_ROLE_PROTECTED,
                    "roleId", "roleId: BUILTIN_ADMIN_PROTECTED");
        }
        // 按解析后结构字段比对（不再手工拼串/前后缀匹配），系统或角色 code 任一不符即未引用。
        boolean referenced = repository.listGrants(systemId, null, null).stream()
                .anyMatch(grant -> refersToRole(PermissionSubjectCodec.parse(grant.subject()), system, role))
                || accessReferenceService.hasRoleAccessReference(systemId, role.code());
        if (referenced) {
            throw new PermissionException(PermissionSystemErrors.ROLE_HAS_GRANTS,
                    "roleId", "roleId: HAS_GRANTS");
        }
        repository.deleteUserRolesByRole(systemId, roleId);
        repository.deleteRole(systemId, roleId);
    }

    @Override
    public List<RoleView> listUserRoles(long systemId, long userId) {
        requireSystem(systemId);
        return repository.listUserRoles(systemId, userId);
    }

    @Override
    @Transactional
    public List<RoleView> replaceUserRoles(long systemId, long userId, List<Long> roleIds) {
        PermissionSystemView system = requireSystem(systemId);
        UserView user = userDirectory.findById(userId)
                .orElseThrow(() -> new PermissionException(PermissionSystemErrors.USER_NOT_FOUND,
                        "userId", "userId: NOT_FOUND"));
        if (user.isArchived()) {
            throw new PermissionException(PermissionSystemErrors.USER_UNAVAILABLE,
                    "userId", "userId: ARCHIVED");
        }
        List<Long> distinctRoleIds = new ArrayList<>();
        if (roleIds != null) {
            for (Long roleId : roleIds) {
                Validation.requireId(roleId, "roleId");
                if (!distinctRoleIds.contains(roleId)) {
                    distinctRoleIds.add(roleId);
                }
            }
        }
        for (Long roleId : distinctRoleIds) {
            get(systemId, roleId);
        }
        requireNotRemovingLastPlatformAdmin(system, userId, distinctRoleIds);
        repository.deleteUserRoles(systemId, userId);
        for (Long roleId : distinctRoleIds) {
            repository.insertUserRole(systemId, userId, roleId);
        }
        return repository.listUserRoles(systemId, userId);
    }

    @Override
    public boolean isLastPlatformAdminHolder(long userId) {
        Optional<PermissionSystemView> builtin = repository.findBuiltinPermissionSystem();
        if (builtin.isEmpty()) {
            return false;
        }
        Optional<RoleView> adminRole = repository.findRoleByCode(builtin.get().id(), PLATFORM_ADMIN_ROLE_CODE);
        if (adminRole.isEmpty() || !adminRole.get().enabled()) {
            return false;
        }
        List<Long> validHolders = validHolderIds(repository.listUserIdsByRole(builtin.get().id(), adminRole.get().id()), null);
        return validHolders.size() == 1 && validHolders.contains(userId);
    }

    /** 内置系统的 platform-admin 角色受保护（不可删、不可禁用），其余角色不受影响。 */
    private boolean isProtectedPlatformAdmin(PermissionSystemView system, RoleView role) {
        return system.builtin() && PLATFORM_ADMIN_ROLE_CODE.equals(role.code());
    }

    /**
     * 最后持有者守卫：本次替换将移除内置管理员持有关系且无其他有效持有者时整单拒绝。
     * 先锁角色行再以当前读计数，并发移除不同持有者被串行化，后到者必然看到更新后计数。
     */
    private void requireNotRemovingLastPlatformAdmin(PermissionSystemView system, long userId, List<Long> distinctRoleIds) {
        if (!system.builtin()) {
            return;
        }
        Optional<RoleView> adminRole = repository.findRoleByCode(system.id(), PLATFORM_ADMIN_ROLE_CODE);
        if (adminRole.isEmpty()) {
            return;
        }
        long adminRoleId = adminRole.get().id();
        boolean currentlyHolds = repository.listUserRoles(system.id(), userId).stream()
                .anyMatch(role -> role.id() == adminRoleId);
        if (!currentlyHolds || distinctRoleIds.contains(adminRoleId)) {
            return;
        }
        repository.lockRoleRow(adminRoleId);
        List<Long> holderIds = repository.listUserIdsByRoleForUpdate(system.id(), adminRoleId);
        if (validHolderIds(holderIds, userId).isEmpty()) {
            throw new PermissionException(PermissionSystemErrors.LAST_PLATFORM_ADMIN_PROTECTED,
                    "userId", "userId: LAST_HOLDER_PROTECTED");
        }
    }

    /** 有效持有者 = 存在、已启用、未锁定、未归档的用户（excludeUserId 为正在被移除者时排除）。 */
    private List<Long> validHolderIds(List<Long> holderIds, Long excludeUserId) {
        List<Long> valid = new ArrayList<>();
        for (Long holderId : holderIds) {
            if (excludeUserId != null && holderId.equals(excludeUserId)) {
                continue;
            }
            Optional<UserView> user = userDirectory.findById(holderId);
            if (user.isPresent() && user.get().isEnabled() && !user.get().isLocked() && !user.get().isArchived()) {
                valid.add(holderId);
            }
        }
        return valid;
    }

    /** 判断已解析主体是否引用给定角色：系统 code 与角色 code 均须匹配（ROLE 取 codes[0]，DEPT_ROLE 取 codes[1]）。 */
    private boolean refersToRole(PermissionSubject subject, PermissionSystemView system, RoleView role) {
        if (subject.systemCode() == null || !subject.systemCode().equals(system.code())) {
            return false;
        }
        if (subject.type() == PermissionSubjectType.ROLE) {
            return subject.codes().get(0).equals(role.code());
        }
        return subject.type() == PermissionSubjectType.DEPT_ROLE
                && subject.codes().get(1).equals(role.code());
    }

    private PermissionSystemView requireSystem(long systemId) {
        return repository.findPermissionSystem(systemId)
                .orElseThrow(() -> new PermissionException(PermissionSystemErrors.PERMISSION_SYSTEM_NOT_FOUND,
                        "systemId", "systemId: NOT_FOUND"));
    }

    private PermissionException roleNotFound(long roleId) {
        return new PermissionException(PermissionSystemErrors.ROLE_NOT_FOUND,
                "roleId", "roleId: " + roleId + " NOT_FOUND");
    }

    private PermissionException invalid(String field, String error) {
        return new PermissionException(PermissionSystemErrors.INVALID_FIELD, field,
                field + ": " + error);
    }
}
