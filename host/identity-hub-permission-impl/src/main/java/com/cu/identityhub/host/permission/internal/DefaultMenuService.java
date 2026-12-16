package com.cu.identityhub.host.permission.internal;

import com.cu.identityhub.host.permission.AuthzCode;
import com.cu.identityhub.host.permission.CreateMenuCommand;
import com.cu.identityhub.host.permission.FunctionView;
import com.cu.identityhub.host.permission.MenuService;
import com.cu.identityhub.host.permission.MenuNode;
import com.cu.identityhub.host.permission.MenuType;
import com.cu.identityhub.host.permission.MenuView;
import com.cu.identityhub.host.permission.OperationCatalogCodec;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSystemErrors;
import com.cu.identityhub.host.permission.UpdateMenuCommand;
import com.cu.identityhub.host.permission.internal.repository.AuthzRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 菜单管理的默认实现：层级校验、类型规则和 function + operation 可见性关联。
 *
 * @author kewen
 * @since 2026-12-10
 */
// 非 final 是刻意为之：create/update/delete 的方法级 @Transactional 需要 CGLIB 代理子类。
public class DefaultMenuService implements MenuService {

    /** 授权仓储。 */
    private final AuthzRepository repository;

    /** 操作目录编解码器。 */
    private final OperationCatalogCodec operationCodec;

    public DefaultMenuService(AuthzRepository repository, OperationCatalogCodec operationCodec) {
        this.repository = repository;
        this.operationCodec = operationCodec;
    }

    @Override
    public List<MenuView> list(long systemId, boolean includeDeleted) {
        requireSystem(systemId);
        return repository.listMenus(systemId, includeDeleted);
    }

    @Override
    public List<MenuNode> tree(long systemId, boolean includeDeleted) {
        return buildTree(repository.listMenus(systemId, includeDeleted));
    }

    @Override
    public MenuView get(long systemId, long menuId) {
        requireSystem(systemId);
        return repository.findMenu(systemId, menuId).orElseThrow(() -> menuNotFound(menuId));
    }

    @Override
    @Transactional
    public MenuView create(long systemId, CreateMenuCommand command) {
        // 父子/成环校验须在锁内复检：先锁系统行串行化同系统菜单写，后续快照读建立在锁之后，
        // 并发对调父子关系时后到事务看到的是先到事务提交后的层级，不会双双通过校验成环。
        repository.lockPermissionSystemRow(systemId);
        requireSystem(systemId);
        if (command == null) {
            throw invalid("request", "REQUIRED");
        }
        String code = AuthzCode.requireValid(command.code(), "code");
        if (repository.existsMenuCode(systemId, code)) {
            throw new PermissionException(PermissionSystemErrors.MENU_ALREADY_EXISTS,
                    "code", "code: ALREADY_EXISTS");
        }
        long parentId = command.parentId() == null ? 0L : command.parentId();
        Parent parent = resolveParent(systemId, parentId);
        MenuType type = parseType(command.type());
        String name = Validation.requireText(command.name(), "name", 128);
        String path = Validation.optionalText(command.path(), "path", 512);
        String redirect = Validation.optionalText(command.redirect(), "redirect", 256);
        String component = Validation.optionalText(command.component(), "component", 128);
        String icon = Validation.optionalText(command.icon(), "icon", 512);
        String meta = Validation.optionalText(command.meta(), "meta", 65535);
        String description = Validation.optionalText(command.description(), "description", 255);
        FunctionLink link = validateFunctionLink(systemId, type, command.functionId(), command.operationCode());
        validateTypeRules(type, path, link);
        MenuView view = new MenuView(0L, systemId, parent.id(), code, name, type.name(), path, redirect,
                component, icon, command.sortOrder() == null ? 0 : command.sortOrder(),
                command.hidden() != null && command.hidden(), meta, link.functionId(), link.operationCode(),
                description, false, 0, 0);
        try {
            return repository.insertMenu(view);
        } catch (DuplicateKeyException e) {
            // 先查后插存在竞态窗口，并发重复提交由唯一键兜底，统一映射为既有已存在业务错误而非 500。
            throw new PermissionException(PermissionSystemErrors.MENU_ALREADY_EXISTS,
                    "code", "code: ALREADY_EXISTS");
        }
    }

    @Override
    @Transactional
    public MenuView update(long systemId, long menuId, UpdateMenuCommand command) {
        // 同 create：锁系统行在前、层级校验在后，移动菜单的成环判定固定在已提交层级上复检。
        repository.lockPermissionSystemRow(systemId);
        MenuView current = get(systemId, menuId);
        if (current.deleted()) {
            throw menuNotFound(menuId);
        }
        if (command == null) {
            throw invalid("request", "REQUIRED");
        }
        long parentId = command.parentId() == null ? current.parentId() : command.parentId();
        Parent parent = resolveParent(systemId, parentId);
        ensureNoCycle(systemId, menuId, parent.id());
        MenuType type = command.type() == null ? parseType(current.type()) : parseType(command.type());
        String name = command.name() == null
                ? current.name() : Validation.requireText(command.name(), "name", 128);
        String path = command.path() == null ? current.path() : Validation.optionalText(command.path(), "path", 512);
        String redirect = command.redirect() == null
                ? current.redirect() : Validation.optionalText(command.redirect(), "redirect", 256);
        String component = command.component() == null
                ? current.component() : Validation.optionalText(command.component(), "component", 128);
        String icon = command.icon() == null ? current.icon() : Validation.optionalText(command.icon(), "icon", 512);
        String meta = command.meta() == null ? current.meta() : Validation.optionalText(command.meta(), "meta", 65535);
        String description = command.description() == null
                ? current.description() : Validation.optionalText(command.description(), "description", 255);
        FunctionLink link = validateFunctionLink(systemId, type, command.functionId(), command.operationCode());
        validateTypeRules(type, path, link);
        MenuView updated = new MenuView(current.id(), systemId, parent.id(), current.code(), name, type.name(),
                path, redirect, component, icon,
                command.sortOrder() == null ? current.sortOrder() : command.sortOrder(),
                command.hidden() == null ? current.hidden() : command.hidden(),
                meta, link.functionId(), link.operationCode(), description, current.deleted(),
                current.createdAt(), 0);
        repository.updateMenu(updated);
        return get(systemId, menuId);
    }

    @Override
    @Transactional
    public void delete(long systemId, long menuId) {
        // 与建/改同锁串行：子节点有无的判定不能与并发新建子节点交错。
        repository.lockPermissionSystemRow(systemId);
        MenuView current = get(systemId, menuId);
        if (current.deleted()) {
            return;
        }
        if (repository.hasMenuChildren(systemId, menuId)) {
            throw new PermissionException(PermissionSystemErrors.MENU_HAS_CHILDREN,
                    "menuId", "menuId: HAS_CHILDREN");
        }
        repository.softDeleteMenu(systemId, menuId);
    }

    private void requireSystem(long systemId) {
        if (repository.findPermissionSystem(systemId).isEmpty()) {
            throw new PermissionException(PermissionSystemErrors.PERMISSION_SYSTEM_NOT_FOUND,
                    "systemId", "systemId: NOT_FOUND");
        }
    }

    private Parent resolveParent(long systemId, long parentId) {
        if (parentId == 0L) {
            return new Parent(0L);
        }
        MenuView parent = repository.findMenu(systemId, parentId)
                .orElseThrow(() -> new PermissionException(PermissionSystemErrors.MENU_NOT_FOUND,
                        "parentId", "parentId: NOT_FOUND"));
        if (parent.deleted()) {
            throw new PermissionException(PermissionSystemErrors.MENU_NOT_FOUND,
                    "parentId", "parentId: DELETED");
        }
        return new Parent(parent.id());
    }

    private void ensureNoCycle(long systemId, long menuId, long parentId) {
        if (parentId == 0L) {
            return;
        }
        if (parentId == menuId) {
            throw new PermissionException(PermissionSystemErrors.MENU_CYCLE, "parentId", "parentId: SELF");
        }
        Map<Long, Long> parents = new LinkedHashMap<>();
        for (MenuView menu : repository.listMenus(systemId, false)) {
            parents.put(menu.id(), menu.parentId() == null ? 0L : menu.parentId());
        }
        // visited 防存量脏环死循环：沿父链重复访问任一节点即视为已有环（或本次将成环），直接拒绝。
        Set<Long> visited = new HashSet<>();
        Long cursor = parentId;
        while (cursor != null && cursor != 0L) {
            if (cursor == menuId) {
                throw new PermissionException(PermissionSystemErrors.MENU_CYCLE, "parentId", "parentId: CYCLE");
            }
            if (!visited.add(cursor)) {
                throw new PermissionException(PermissionSystemErrors.MENU_CYCLE,
                        "parentId", "parentId: EXISTING_CYCLE");
            }
            cursor = parents.get(cursor);
        }
    }

    private MenuType parseType(String type) {
        if (type == null) {
            throw new PermissionException(PermissionSystemErrors.INVALID_MENU_TYPE, "type", "type: REQUIRED");
        }
        try {
            return MenuType.valueOf(type);
        } catch (IllegalArgumentException e) {
            throw new PermissionException(PermissionSystemErrors.INVALID_MENU_TYPE, "type", "type: INVALID");
        }
    }

    private FunctionLink validateFunctionLink(long systemId, MenuType type,
                                              Long functionId, String operationCode) {
        if (functionId == null) {
            if (operationCode != null) {
                throw new PermissionException(PermissionSystemErrors.INVALID_OPERATION,
                        "operationCode", "operationCode: FUNCTION_REQUIRED");
            }
            return new FunctionLink(null, null);
        }
        FunctionView function = repository.findFunction(systemId, functionId)
                .orElseThrow(() -> new PermissionException(PermissionSystemErrors.FUNCTION_NOT_FOUND,
                        "functionId", "functionId: NOT_FOUND"));
        if (function.deleted()) {
            throw new PermissionException(PermissionSystemErrors.FUNCTION_NOT_FOUND,
                    "functionId", "functionId: DELETED");
        }
        String normalized = operationCode;
        if (normalized != null && !"*".equals(normalized)) {
            AuthzCode.requireValid(normalized, "operationCode");
            if (!operationCodec.containsOperation(function.operations(), normalized)) {
                throw new PermissionException(PermissionSystemErrors.INVALID_OPERATION,
                        "operationCode", "operationCode: NOT_IN_CATALOG");
            }
        }
        return new FunctionLink(function.id(), normalized);
    }

    private void validateTypeRules(MenuType type, String path, FunctionLink link) {
        switch (type) {
            case DIRECTORY -> {
                if (link.functionId() != null) {
                    throw new PermissionException(PermissionSystemErrors.INVALID_MENU_TYPE,
                            "functionId", "functionId: DIRECTORY_NOT_ALLOWED");
                }
            }
            case MENU -> {
                if (path == null) {
                    throw new PermissionException(PermissionSystemErrors.INVALID_FIELD,
                            "path", "path: REQUIRED");
                }
            }
            case BUTTON -> {
                if (link.functionId() == null || link.operationCode() == null) {
                    throw new PermissionException(PermissionSystemErrors.INVALID_OPERATION,
                            "operationCode", "operationCode: REQUIRED");
                }
            }
            case EXTERNAL -> {
                if (path == null) {
                    throw new PermissionException(PermissionSystemErrors.INVALID_FIELD,
                            "path", "path: REQUIRED");
                }
            }
            default -> throw new PermissionException(PermissionSystemErrors.INVALID_MENU_TYPE,
                    "type", "type: INVALID");
        }
    }

    private List<MenuNode> buildTree(List<MenuView> menus) {
        Map<Long, MenuView> byId = new LinkedHashMap<>();
        Map<Long, List<MenuView>> childrenByParent = new LinkedHashMap<>();
        for (MenuView menu : menus) {
            byId.put(menu.id(), menu);
            long parentId = menu.parentId() == null ? 0L : menu.parentId();
            childrenByParent.computeIfAbsent(parentId, key -> new ArrayList<>()).add(menu);
        }
        return roots(menus, byId).stream()
                .map(menu -> toNode(menu, childrenByParent))
                .toList();
    }

    private List<MenuView> roots(List<MenuView> menus, Map<Long, MenuView> byId) {
        List<MenuView> roots = new ArrayList<>();
        for (MenuView menu : menus) {
            long parentId = menu.parentId() == null ? 0L : menu.parentId();
            if (parentId == 0L || !byId.containsKey(parentId)) {
                roots.add(menu);
            }
        }
        return roots;
    }

    private MenuNode toNode(MenuView menu, Map<Long, List<MenuView>> childrenByParent) {
        List<MenuNode> children = childrenByParent.getOrDefault(menu.id(), List.of()).stream()
                .map(child -> toNode(child, childrenByParent))
                .toList();
        return new MenuNode(menu.id(), menu.systemId(), menu.parentId(), menu.code(), menu.name(), menu.type(),
                menu.path(), menu.redirect(), menu.component(), menu.icon(), menu.sortOrder(), menu.hidden(),
                menu.meta(), menu.functionId(), menu.operationCode(), menu.description(), menu.deleted(),
                menu.createdAt(), menu.updatedAt(), children);
    }

    private PermissionException menuNotFound(long menuId) {
        return new PermissionException(PermissionSystemErrors.MENU_NOT_FOUND,
                "menuId", "menuId: " + menuId + " NOT_FOUND");
    }

    private PermissionException invalid(String field, String error) {
        return new PermissionException(PermissionSystemErrors.INVALID_FIELD, field,
                field + ": " + error);
    }

    private record Parent(long id) {
    }

    private record FunctionLink(Long functionId, String operationCode) {
    }
}
