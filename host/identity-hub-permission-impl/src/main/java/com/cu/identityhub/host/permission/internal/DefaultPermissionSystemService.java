package com.cu.identityhub.host.permission.internal;

import com.cu.identityhub.host.permission.AuthzCode;
import com.cu.identityhub.host.permission.CreatePermissionSystemCommand;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSystemErrors;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.permission.UpdatePermissionSystemCommand;
import com.cu.identityhub.host.permission.internal.repository.AuthzRepository;
import org.springframework.dao.DuplicateKeyException;

import java.util.List;

/**
 * 权限系统管理的默认实现：负责 code/名称校验、内置系统保护和引用检查。
 *
 * @author kewen
 * @since 2026-12-10
 */
public final class DefaultPermissionSystemService implements PermissionSystemService {

    /** 授权仓储。 */
    private final AuthzRepository repository;

    public DefaultPermissionSystemService(AuthzRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<PermissionSystemView> list() {
        return repository.listPermissionSystems();
    }

    @Override
    public PermissionSystemView get(long systemId) {
        return repository.findPermissionSystem(systemId)
                .orElseThrow(() -> notFound(systemId));
    }

    @Override
    public PermissionSystemView create(CreatePermissionSystemCommand command) {
        if (command == null) {
            throw new PermissionException(PermissionSystemErrors.INVALID_FIELD, "request", "request: REQUIRED");
        }
        String code = AuthzCode.requireValid(command.code(), "code");
        String name = Validation.requireText(command.name(), "name", 128);
        String description = Validation.optionalText(command.description(), "description", 255);
        if (repository.existsPermissionSystemCode(code)) {
            throw new PermissionException(PermissionSystemErrors.PERMISSION_SYSTEM_ALREADY_EXISTS,
                    "code", "code: ALREADY_EXISTS");
        }
        try {
            return repository.insertPermissionSystem(new CreatePermissionSystemCommand(code, name, description));
        } catch (DuplicateKeyException e) {
            // 先查后插存在竞态窗口，并发重复提交由唯一键兜底，统一映射为既有已存在业务错误而非 500。
            throw new PermissionException(PermissionSystemErrors.PERMISSION_SYSTEM_ALREADY_EXISTS,
                    "code", "code: ALREADY_EXISTS");
        }
    }

    @Override
    public PermissionSystemView update(long systemId, UpdatePermissionSystemCommand command) {
        PermissionSystemView current = get(systemId);
        if (command == null) {
            throw new PermissionException(PermissionSystemErrors.INVALID_FIELD, "request", "request: REQUIRED");
        }
        String name = Validation.requireText(command.name(), "name", 128);
        String description = Validation.optionalText(command.description(), "description", 255);
        repository.updatePermissionSystem(systemId, name, description, current.enabled());
        return get(systemId);
    }

    @Override
    public PermissionSystemView setEnabled(long systemId, boolean enabled) {
        PermissionSystemView current = get(systemId);
        if (current.builtin() && !enabled) {
            throw new PermissionException(PermissionSystemErrors.BUILTIN_PERMISSION_SYSTEM_PROTECTED,
                    "enabled", "enabled: BUILTIN_SYSTEM");
        }
        repository.updatePermissionSystem(systemId, current.name(), current.description(), enabled);
        return get(systemId);
    }

    @Override
    public void delete(long systemId) {
        PermissionSystemView current = get(systemId);
        if (current.builtin()) {
            throw new PermissionException(PermissionSystemErrors.BUILTIN_PERMISSION_SYSTEM_PROTECTED,
                    "systemId", "systemId: BUILTIN_SYSTEM");
        }
        if (hasOwnReferences(systemId)) {
            throw new PermissionException(PermissionSystemErrors.PERMISSION_SYSTEM_HAS_REFERENCES,
                    "systemId", "systemId: HAS_REFERENCES");
        }
        repository.deletePermissionSystem(systemId);
    }

    @Override
    public PermissionSystemView findBuiltin() {
        return repository.findBuiltinPermissionSystem()
                .orElseThrow(() -> new IllegalStateException("Built-in permission system is missing"));
    }

    @Override
    public PermissionSystemView requireBindable(long systemId) {
        PermissionSystemView system = get(systemId);
        if (system.builtin()) {
            throw new PermissionException(PermissionSystemErrors.INVALID_PERMISSION_SYSTEM_BINDING,
                    "systemId", "systemId: BUILTIN_SYSTEM");
        }
        if (!system.enabled()) {
            throw new PermissionException(PermissionSystemErrors.PERMISSION_SYSTEM_DISABLED,
                    "systemId", "systemId: DISABLED");
        }
        return system;
    }

    @Override
    public boolean hasOwnReferences(long systemId) {
        return !repository.listRoles(systemId).isEmpty()
                || !repository.listFunctions(systemId, true).isEmpty()
                || !repository.listGrants(systemId, null, null).isEmpty()
                || !repository.listMenus(systemId, true).isEmpty();
    }

    private PermissionException notFound(long systemId) {
        return new PermissionException(PermissionSystemErrors.PERMISSION_SYSTEM_NOT_FOUND,
                "systemId", "systemId: " + systemId + " NOT_FOUND");
    }
}
