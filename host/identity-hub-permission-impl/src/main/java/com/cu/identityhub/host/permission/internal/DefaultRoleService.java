package com.cu.identityhub.host.permission.internal;

import com.cu.identityhub.host.permission.AuthzCode;
import com.cu.identityhub.host.permission.CreateRoleCommand;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSystemErrors;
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

    public DefaultRoleService(AuthzRepository repository, UserDirectory userDirectory) {
        this.repository = repository;
        this.userDirectory = userDirectory;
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
        repository.updateRole(systemId, roleId, current.name(), current.description(), enabled);
        return get(systemId, roleId);
    }

    @Override
    @Transactional
    public void delete(long systemId, long roleId) {
        RoleView role = get(systemId, roleId);
        PermissionSystemView system = requireSystem(systemId);
        String roleSubject = system.code() + ":ROLE:" + role.code();
        String deptRolePrefix = system.code() + ":DEPT_ROLE:";
        String deptRoleSuffix = ":" + role.code();
        boolean referenced = repository.listGrants(systemId, null, null).stream()
                .anyMatch(grant -> grant.subject().equals(roleSubject)
                        || (grant.subject().startsWith(deptRolePrefix)
                        && grant.subject().endsWith(deptRoleSuffix)));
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
        requireSystem(systemId);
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
        repository.deleteUserRoles(systemId, userId);
        for (Long roleId : distinctRoleIds) {
            repository.insertUserRole(systemId, userId, roleId);
        }
        return repository.listUserRoles(systemId, userId);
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
