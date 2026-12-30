package com.cu.identityhub.host.permission.internal;

import com.cu.identityhub.host.application.ApplicationAccessReferenceService;
import com.cu.identityhub.host.dictionary.DictionaryTypes;
import com.cu.identityhub.host.dictionary.DictionaryValueService;
import com.cu.identityhub.host.permission.AuthzCode;
import com.cu.identityhub.host.permission.CreateRoleCommand;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSystemErrors;
import com.cu.identityhub.host.permission.PermissionSubject;
import com.cu.identityhub.host.permission.PermissionSubjectCodec;
import com.cu.identityhub.host.permission.PermissionSubjectType;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.permission.RoleDetailView;
import com.cu.identityhub.host.permission.RoleService;
import com.cu.identityhub.host.permission.RoleView;
import com.cu.identityhub.host.permission.UpdateRoleCommand;
import com.cu.identityhub.host.permission.internal.repository.AuthzRepository;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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

    /** 平台管理员保护守卫：删/禁/最后持有者规则只此一处校验（见 PlatformAdminProtection）。 */
    private final PlatformAdminProtection platformAdminProtection;

    /** 数据字典值服务：ROLE 类型扩展值装配、同事务写入与删除清理。 */
    private final DictionaryValueService dictionaryValueService;

    public DefaultRoleService(AuthzRepository repository, UserDirectory userDirectory,
                              ApplicationAccessReferenceService accessReferenceService,
                              DictionaryValueService dictionaryValueService) {
        this.repository = repository;
        this.userDirectory = userDirectory;
        this.accessReferenceService = accessReferenceService;
        this.platformAdminProtection = new PlatformAdminProtection(repository, userDirectory);
        this.dictionaryValueService = dictionaryValueService;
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
    public RoleDetailView getDetail(long systemId, long roleId) {
        RoleView role = get(systemId, roleId);
        Map<String, String> dicts = dictionaryValueService
                .mapValuesByTargets(DictionaryTypes.ROLE, List.of(roleId))
                .getOrDefault(roleId, Map.of());
        return new RoleDetailView(
                role.id(), role.systemId(), role.code(), role.name(), role.description(),
                role.enabled(), role.createdAt(), role.updatedAt(), dicts);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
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
        RoleView created;
        try {
            created = repository.insertRole(systemId, new CreateRoleCommand(code, name, description, null));
        } catch (DuplicateKeyException e) {
            // 先查后插存在竞态窗口，并发重复提交由唯一键兜底，统一映射为既有已存在业务错误而非 500。
            throw new PermissionException(PermissionSystemErrors.ROLE_ALREADY_EXISTS, "code", "code: ALREADY_EXISTS");
        }
        dictionaryValueService.replaceValues(DictionaryTypes.ROLE, created.id(), command.dicts());
        return created;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RoleView update(long systemId, long roleId, UpdateRoleCommand command) {
        RoleView current = get(systemId, roleId);
        if (command == null) {
            throw invalid("request", "REQUIRED");
        }
        String name = Validation.requireText(command.name(), "name", 128);
        String description = Validation.optionalText(command.description(), "description", 255);
        repository.updateRole(systemId, roleId, name, description, current.enabled());
        dictionaryValueService.replaceValuesOnUpdate(DictionaryTypes.ROLE, roleId, command.dicts());
        return get(systemId, roleId);
    }

    @Override
    public RoleView setEnabled(long systemId, long roleId, boolean enabled) {
        RoleView current = get(systemId, roleId);
        PermissionSystemView system = requireSystem(systemId);
        platformAdminProtection.assertCanDisable(system, current, enabled);
        repository.updateRole(systemId, roleId, current.name(), current.description(), enabled);
        return get(systemId, roleId);
    }

    @Override
    @Transactional
    public void delete(long systemId, long roleId) {
        RoleView role = get(systemId, roleId);
        PermissionSystemView system = requireSystem(systemId);
        platformAdminProtection.assertCanDelete(system, role);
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
        dictionaryValueService.deleteByTarget(DictionaryTypes.ROLE, roleId);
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
        platformAdminProtection.assertNotRemovingLastHolder(system, userId, distinctRoleIds);
        repository.deleteUserRoles(systemId, userId);
        for (Long roleId : distinctRoleIds) {
            repository.insertUserRole(systemId, userId, roleId);
        }
        return repository.listUserRoles(systemId, userId);
    }

    @Override
    public boolean isLastPlatformAdminHolder(long userId) {
        return platformAdminProtection.isLastHolder(userId);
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
