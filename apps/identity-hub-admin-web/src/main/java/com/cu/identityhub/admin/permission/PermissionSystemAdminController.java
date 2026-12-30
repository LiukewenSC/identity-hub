package com.cu.identityhub.admin.permission;

import com.cu.identityhub.host.permission.AddGrantCommand;
import com.cu.identityhub.host.permission.AllowedOperation;
import com.cu.identityhub.host.permission.CreateFunctionCommand;
import com.cu.identityhub.host.permission.CreateMenuCommand;
import com.cu.identityhub.host.permission.CreateRoleCommand;
import com.cu.identityhub.host.permission.FunctionOperation;
import com.cu.identityhub.host.permission.FunctionService;
import com.cu.identityhub.host.permission.FunctionView;
import com.cu.identityhub.host.permission.GrantItem;
import com.cu.identityhub.host.permission.GrantService;
import com.cu.identityhub.host.permission.GrantView;
import com.cu.identityhub.host.permission.MenuService;
import com.cu.identityhub.host.permission.MenuView;
import com.cu.identityhub.host.permission.PermissionEvaluationService;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionPreview;
import com.cu.identityhub.host.permission.PermissionSystemErrors;
import com.cu.identityhub.host.permission.RoleDetailView;
import com.cu.identityhub.host.permission.RoleService;
import com.cu.identityhub.host.permission.RoleView;
import com.cu.identityhub.host.permission.UpdateFunctionCommand;
import com.cu.identityhub.host.permission.UpdateMenuCommand;
import com.cu.identityhub.host.permission.UpdateRoleCommand;
import com.cu.identityhub.admin.permission.dto.AddGrantReq;
import com.cu.identityhub.admin.permission.dto.AllowedOperationResp;
import com.cu.identityhub.admin.permission.dto.CreateFunctionReq;
import com.cu.identityhub.admin.permission.dto.CreateMenuReq;
import com.cu.identityhub.admin.permission.dto.CreatePermissionSystemReq;
import com.cu.identityhub.admin.permission.dto.CreateRoleReq;
import com.cu.identityhub.admin.permission.dto.FunctionOperationReq;
import com.cu.identityhub.admin.permission.dto.FunctionOperationResp;
import com.cu.identityhub.admin.permission.dto.FunctionResp;
import com.cu.identityhub.admin.permission.dto.GrantItemReq;
import com.cu.identityhub.admin.permission.dto.GrantResp;
import com.cu.identityhub.admin.permission.dto.MenuResp;
import com.cu.identityhub.admin.permission.dto.MenuTreeResp;
import com.cu.identityhub.admin.permission.dto.PermissionPreviewResp;
import com.cu.identityhub.admin.permission.dto.PermissionSystemResp;
import com.cu.identityhub.admin.permission.dto.ReplaceRoleGrantsReq;
import com.cu.identityhub.admin.permission.dto.ReplaceUserRolesReq;
import com.cu.identityhub.admin.permission.dto.RoleDetailResp;
import com.cu.identityhub.admin.permission.dto.RoleResp;
import com.cu.identityhub.admin.permission.dto.SetEnabledReq;
import com.cu.identityhub.admin.permission.dto.UpdateFunctionReq;
import com.cu.identityhub.admin.permission.dto.UpdateMenuReq;
import com.cu.identityhub.admin.permission.dto.UpdatePermissionSystemReq;
import com.cu.identityhub.admin.permission.dto.UpdateRoleReq;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.audit.Audited;
import com.cu.identityhub.admin.security.AdminFunction;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 权限系统管理接口：权限系统、角色、用户角色、功能、授权、菜单和授权预览。
 * 所有请求由 AdminSessionFilter 保护；宿主 Req/Resp 在此与库 Command/读模型互转，线格式归宿主所有。
 *
 * @author kewen
 * @since 2026-12-10
 */
@RestController
@RequestMapping("/api/admin/v1/permission-systems")
public class PermissionSystemAdminController {

    /** 权限系统编排服务。 */
    private final PermissionSystemAdminService systemService;

    /** 角色管理。 */
    private final RoleService roleService;

    /** 功能管理。 */
    private final FunctionService functionService;

    /** 授权管理。 */
    private final GrantService grantService;

    /** 菜单管理。 */
    private final MenuService menuService;

    /** 授权判定。 */
    private final PermissionEvaluationService evaluation;

    public PermissionSystemAdminController(PermissionSystemAdminService systemService,
                                           RoleService roleService,
                                           FunctionService functionService,
                                           GrantService grantService,
                                           MenuService menuService,
                                           PermissionEvaluationService evaluation) {
        this.systemService = systemService;
        this.roleService = roleService;
        this.functionService = functionService;
        this.grantService = grantService;
        this.menuService = menuService;
        this.evaluation = evaluation;
    }

    /** 返回全部权限系统。 */
    @GetMapping
    @AdminFunction(function = "authz-permission-system", operation = "read")
    public ApiResult<List<PermissionSystemResp>> list() {
        return ApiResult.ok(systemService.list());
    }

    /** 创建权限系统。 */
    @PostMapping
    @Audited(action = "admin.permission_system.created", targetType = "PERMISSION_SYSTEM")
    @AdminFunction(function = "authz-permission-system", operation = "create")
    public ApiResult<PermissionSystemResp> create(@RequestBody CreatePermissionSystemReq request) {
        return ApiResult.ok(systemService.create(request));
    }

    /** 查询权限系统详情。 */
    @GetMapping("/{systemId}")
    @AdminFunction(function = "authz-permission-system", operation = "read")
    public ApiResult<PermissionSystemResp> get(@PathVariable long systemId) {
        return ApiResult.ok(systemService.get(systemId));
    }

    /** 修改权限系统名称和描述。 */
    @PutMapping("/{systemId}")
    @Audited(action = "admin.permission_system.updated", targetType = "PERMISSION_SYSTEM",
            targetIdParam = "systemId")
    @AdminFunction(function = "authz-permission-system", operation = "update")
    public ApiResult<PermissionSystemResp> update(@PathVariable long systemId,
                                                  @RequestBody UpdatePermissionSystemReq request) {
        return ApiResult.ok(systemService.update(systemId, request));
    }

    /** 启用或禁用权限系统。 */
    @PatchMapping("/{systemId}/enabled")
    @Audited(action = "admin.permission_system.enabled", targetType = "PERMISSION_SYSTEM",
            targetIdParam = "systemId")
    @AdminFunction(function = "authz-permission-system", operation = "enable")
    public ApiResult<PermissionSystemResp> setEnabled(@PathVariable long systemId,
                                                      @RequestBody SetEnabledReq request) {
        return ApiResult.ok(systemService.setEnabled(systemId, requireEnabled(request)));
    }

    /** 删除权限系统；仍被应用或授权数据引用时拒绝。 */
    @DeleteMapping("/{systemId}")
    @Audited(action = "admin.permission_system.deleted", targetType = "PERMISSION_SYSTEM",
            targetIdParam = "systemId")
    @AdminFunction(function = "authz-permission-system", operation = "delete")
    public ApiResult<Void> delete(@PathVariable long systemId) {
        systemService.delete(systemId);
        return ApiResult.ok();
    }

    /** 返回权限系统下的角色。 */
    @GetMapping("/{systemId}/roles")
    @AdminFunction(function = "authz-role", operation = "read")
    public ApiResult<List<RoleResp>> listRoles(@PathVariable long systemId) {
        return ApiResult.ok(roleService.list(systemId).stream()
                .map(PermissionSystemAdminController::toRoleResp).toList());
    }

    /** 创建角色。 */
    @PostMapping("/{systemId}/roles")
    @Audited(action = "admin.role.created", targetType = "ROLE")
    @AdminFunction(function = "authz-role", operation = "create")
    public ApiResult<RoleResp> createRole(@PathVariable long systemId,
                                          @RequestBody CreateRoleReq request) {
        return ApiResult.ok(toRoleResp(roleService.create(systemId, toCreateRoleCommand(request))));
    }

    /** 查询角色详情，包含 ROLE 类型有效字典值。 */
    @GetMapping("/{systemId}/roles/{roleId}")
    @AdminFunction(function = "authz-role", operation = "read")
    public ApiResult<RoleDetailResp> getRole(@PathVariable long systemId, @PathVariable long roleId) {
        return ApiResult.ok(toRoleDetailResp(roleService.getDetail(systemId, roleId)));
    }

    /** 修改角色名称和描述。 */
    @PutMapping("/{systemId}/roles/{roleId}")
    @Audited(action = "admin.role.updated", targetType = "ROLE", targetIdParam = "roleId")
    @AdminFunction(function = "authz-role", operation = "update")
    public ApiResult<RoleResp> updateRole(@PathVariable long systemId, @PathVariable long roleId,
                                          @RequestBody UpdateRoleReq request) {
        return ApiResult.ok(toRoleResp(roleService.update(systemId, roleId, toUpdateRoleCommand(request))));
    }

    /** 启用或禁用角色。 */
    @PatchMapping("/{systemId}/roles/{roleId}/enabled")
    @Audited(action = "admin.role.enabled", targetType = "ROLE", targetIdParam = "roleId")
    @AdminFunction(function = "authz-role", operation = "enable")
    public ApiResult<RoleResp> setRoleEnabled(@PathVariable long systemId, @PathVariable long roleId,
                                              @RequestBody SetEnabledReq request) {
        return ApiResult.ok(toRoleResp(roleService.setEnabled(systemId, roleId, requireEnabled(request))));
    }

    /** 删除角色；仍被授权引用时拒绝。 */
    @DeleteMapping("/{systemId}/roles/{roleId}")
    @Audited(action = "admin.role.deleted", targetType = "ROLE", targetIdParam = "roleId")
    @AdminFunction(function = "authz-role", operation = "delete")
    public ApiResult<Void> deleteRole(@PathVariable long systemId, @PathVariable long roleId) {
        roleService.delete(systemId, roleId);
        return ApiResult.ok();
    }

    /** 返回用户在权限系统下的角色。 */
    @GetMapping("/{systemId}/users/{userId}/roles")
    @AdminFunction(function = "authz-role", operation = "read")
    public ApiResult<List<RoleResp>> listUserRoles(@PathVariable long systemId, @PathVariable long userId) {
        return ApiResult.ok(roleService.listUserRoles(systemId, userId).stream()
                .map(PermissionSystemAdminController::toRoleResp).toList());
    }

    /** 批量替换用户在权限系统下的角色。 */
    @PutMapping("/{systemId}/users/{userId}/roles")
    @Audited(action = "admin.user_roles.replaced", targetType = "USER", targetIdParam = "userId")
    @AdminFunction(function = "authz-role", operation = "assign-users")
    public ApiResult<List<RoleResp>> replaceUserRoles(@PathVariable long systemId, @PathVariable long userId,
                                                      @RequestBody ReplaceUserRolesReq request) {
        return ApiResult.ok(roleService.replaceUserRoles(systemId, userId,
                request == null ? List.of() : request.roleIds()).stream()
                .map(PermissionSystemAdminController::toRoleResp).toList());
    }

    /** 返回功能资源。 */
    @GetMapping("/{systemId}/functions")
    @AdminFunction(function = "authz-function", operation = "read")
    public ApiResult<List<FunctionResp>> listFunctions(@PathVariable long systemId,
                                                       @RequestParam(defaultValue = "false") boolean includeDeleted) {
        return ApiResult.ok(functionService.list(systemId, includeDeleted).stream()
                .map(PermissionSystemAdminController::toFunctionResp).toList());
    }

    /** 创建功能资源。 */
    @PostMapping("/{systemId}/functions")
    @Audited(action = "admin.function.created", targetType = "FUNCTION")
    @AdminFunction(function = "authz-function", operation = "create")
    public ApiResult<FunctionResp> createFunction(@PathVariable long systemId,
                                                  @RequestBody CreateFunctionReq request) {
        return ApiResult.ok(toFunctionResp(functionService.create(systemId, toCreateFunctionCommand(request))));
    }

    /** 查询功能详情。 */
    @GetMapping("/{systemId}/functions/{functionId}")
    @AdminFunction(function = "authz-function", operation = "read")
    public ApiResult<FunctionResp> getFunction(@PathVariable long systemId, @PathVariable long functionId) {
        return ApiResult.ok(toFunctionResp(functionService.get(systemId, functionId)));
    }

    /** 修改功能名称、描述和操作目录。 */
    @PutMapping("/{systemId}/functions/{functionId}")
    @Audited(action = "admin.function.updated", targetType = "FUNCTION", targetIdParam = "functionId")
    @AdminFunction(function = "authz-function", operation = "update")
    public ApiResult<FunctionResp> updateFunction(@PathVariable long systemId, @PathVariable long functionId,
                                                  @RequestBody UpdateFunctionReq request) {
        return ApiResult.ok(toFunctionResp(functionService.update(systemId, functionId,
                toUpdateFunctionCommand(request))));
    }

    /** 启用或禁用功能。 */
    @PatchMapping("/{systemId}/functions/{functionId}/enabled")
    @Audited(action = "admin.function.enabled", targetType = "FUNCTION", targetIdParam = "functionId")
    @AdminFunction(function = "authz-function", operation = "enable")
    public ApiResult<FunctionResp> setFunctionEnabled(@PathVariable long systemId, @PathVariable long functionId,
                                                      @RequestBody SetEnabledReq request) {
        return ApiResult.ok(toFunctionResp(functionService.setEnabled(systemId, functionId,
                requireEnabled(request))));
    }

    /** 软删除功能。 */
    @DeleteMapping("/{systemId}/functions/{functionId}")
    @Audited(action = "admin.function.deleted", targetType = "FUNCTION", targetIdParam = "functionId")
    @AdminFunction(function = "authz-function", operation = "delete")
    public ApiResult<Void> deleteFunction(@PathVariable long systemId, @PathVariable long functionId) {
        functionService.delete(systemId, functionId);
        return ApiResult.ok();
    }

    /** 查询授权；functionId 和 roleId 均可选。 */
    @GetMapping("/{systemId}/grants")
    @AdminFunction(function = "authz-grant", operation = "read")
    public ApiResult<List<GrantResp>> listGrants(@PathVariable long systemId,
                                                 @RequestParam(required = false) Long functionId,
                                                 @RequestParam(required = false) Long roleId) {
        return ApiResult.ok(grantService.list(systemId, functionId, roleId).stream()
                .map(PermissionSystemAdminController::toGrantResp).toList());
    }

    /** 新增一条授权。 */
    @PostMapping("/{systemId}/grants")
    @Audited(action = "admin.grant.added", targetType = "GRANT")
    @AdminFunction(function = "authz-grant", operation = "create")
    public ApiResult<GrantResp> addGrant(@PathVariable long systemId,
                                         @RequestBody AddGrantReq request) {
        return ApiResult.ok(toGrantResp(grantService.add(systemId, toAddGrantCommand(request))));
    }

    /** 删除一条授权。 */
    @DeleteMapping("/{systemId}/grants/{grantId}")
    @Audited(action = "admin.grant.deleted", targetType = "GRANT", targetIdParam = "grantId")
    @AdminFunction(function = "authz-grant", operation = "delete")
    public ApiResult<Void> deleteGrant(@PathVariable long systemId, @PathVariable long grantId) {
        grantService.delete(systemId, grantId);
        return ApiResult.ok();
    }

    /** 以传入集合替换某角色的全部授权。 */
    @PutMapping("/{systemId}/roles/{roleId}/grants")
    @Audited(action = "admin.role_grants.replaced", targetType = "ROLE", targetIdParam = "roleId")
    @AdminFunction(function = "authz-grant", operation = "replace-role-grants")
    public ApiResult<List<GrantResp>> replaceRoleGrants(@PathVariable long systemId, @PathVariable long roleId,
                                                        @RequestBody ReplaceRoleGrantsReq request) {
        List<GrantItem> grants = request == null || request.grants() == null
                ? List.of()
                : request.grants().stream().map(PermissionSystemAdminController::toGrantItem).toList();
        return ApiResult.ok(grantService.replaceRoleGrants(systemId, roleId, grants).stream()
                .map(PermissionSystemAdminController::toGrantResp).toList());
    }

    /** 返回菜单列表。 */
    @GetMapping("/{systemId}/menus")
    @AdminFunction(function = "authz-menu", operation = "read")
    public ApiResult<List<MenuResp>> listMenus(@PathVariable long systemId,
                                               @RequestParam(defaultValue = "false") boolean includeDeleted) {
        return ApiResult.ok(menuService.list(systemId, includeDeleted).stream()
                .map(PermissionSystemAdminController::toMenuResp).toList());
    }

    /** 返回菜单树。 */
    @GetMapping("/{systemId}/menus/tree")
    @AdminFunction(function = "authz-menu", operation = "read")
    public ApiResult<List<MenuTreeResp>> menuTree(@PathVariable long systemId,
                                                  @RequestParam(defaultValue = "false") boolean includeDeleted) {
        return ApiResult.ok(menuService.tree(systemId, includeDeleted).stream()
                .map(MenuTreeResp::from).toList());
    }

    /** 创建菜单。 */
    @PostMapping("/{systemId}/menus")
    @Audited(action = "admin.menu.created", targetType = "MENU")
    @AdminFunction(function = "authz-menu", operation = "create")
    public ApiResult<MenuResp> createMenu(@PathVariable long systemId,
                                          @RequestBody CreateMenuReq request) {
        return ApiResult.ok(toMenuResp(menuService.create(systemId, toCreateMenuCommand(request))));
    }

    /** 查询菜单详情。 */
    @GetMapping("/{systemId}/menus/{menuId}")
    @AdminFunction(function = "authz-menu", operation = "read")
    public ApiResult<MenuResp> getMenu(@PathVariable long systemId, @PathVariable long menuId) {
        return ApiResult.ok(toMenuResp(menuService.get(systemId, menuId)));
    }

    /** 修改菜单。 */
    @PutMapping("/{systemId}/menus/{menuId}")
    @Audited(action = "admin.menu.updated", targetType = "MENU", targetIdParam = "menuId")
    @AdminFunction(function = "authz-menu", operation = "update")
    public ApiResult<MenuResp> updateMenu(@PathVariable long systemId, @PathVariable long menuId,
                                          @RequestBody UpdateMenuReq request) {
        return ApiResult.ok(toMenuResp(menuService.update(systemId, menuId, toUpdateMenuCommand(request))));
    }

    /** 软删除菜单；存在子节点时拒绝。 */
    @DeleteMapping("/{systemId}/menus/{menuId}")
    @Audited(action = "admin.menu.deleted", targetType = "MENU", targetIdParam = "menuId")
    @AdminFunction(function = "authz-menu", operation = "delete")
    public ApiResult<Void> deleteMenu(@PathVariable long systemId, @PathVariable long menuId) {
        menuService.delete(systemId, menuId);
        return ApiResult.ok();
    }

    /** 预览用户在权限系统下的主体、操作和菜单。 */
    @GetMapping("/{systemId}/preview")
    @AdminFunction(function = "authz-grant", operation = "preview")
    public ApiResult<PermissionPreviewResp> preview(@PathVariable long systemId,
                                                    @RequestParam String employeeNo) {
        return ApiResult.ok(toPreviewResp(evaluation.preview(systemId, employeeNo)));
    }

    /** 按用户主键预览授权。 */
    @GetMapping("/{systemId}/preview/users/{userId}")
    @AdminFunction(function = "authz-grant", operation = "preview")
    public ApiResult<PermissionPreviewResp> previewByUserId(@PathVariable long systemId,
                                                            @PathVariable long userId) {
        return ApiResult.ok(toPreviewResp(evaluation.previewByUserId(systemId, userId)));
    }

    private boolean requireEnabled(SetEnabledReq request) {
        if (request == null || request.enabled() == null) {
            throw new PermissionException(PermissionSystemErrors.INVALID_FIELD,
                    "enabled", "enabled: REQUIRED");
        }
        return request.enabled();
    }

    // 请求为 null 时保留 null 命令下传库校验，避免控制器层把业务校验异常变成空指针。
    private static CreateRoleCommand toCreateRoleCommand(CreateRoleReq request) {
        return request == null ? null
                : new CreateRoleCommand(request.code(), request.name(), request.description(), request.dicts());
    }

    private static UpdateRoleCommand toUpdateRoleCommand(UpdateRoleReq request) {
        return request == null ? null
                : new UpdateRoleCommand(request.name(), request.description(), request.dicts());
    }

    private static CreateFunctionCommand toCreateFunctionCommand(CreateFunctionReq request) {
        return request == null ? null
                : new CreateFunctionCommand(request.code(), request.name(), request.description(),
                        toFunctionOperations(request.operations()));
    }

    private static UpdateFunctionCommand toUpdateFunctionCommand(UpdateFunctionReq request) {
        return request == null ? null
                : new UpdateFunctionCommand(request.name(), request.description(),
                        toFunctionOperations(request.operations()));
    }

    private static List<FunctionOperation> toFunctionOperations(List<FunctionOperationReq> operations) {
        if (operations == null) {
            return null;
        }
        // 数组元素为 null 时按字段错误拒绝（400），禁止解引用逸出 NPE 变 500。
        return operations.stream().map(op -> {
            if (op == null) {
                throw new PermissionException(PermissionSystemErrors.INVALID_FIELD,
                        "operations", "operations: INVALID_ELEMENT");
            }
            return new FunctionOperation(op.code(), op.name(), op.endpoint());
        }).toList();
    }

    private static AddGrantCommand toAddGrantCommand(AddGrantReq request) {
        return request == null ? null
                : new AddGrantCommand(request.functionId(), request.operationCode(),
                        request.subject(), request.description());
    }

    private static GrantItem toGrantItem(GrantItemReq request) {
        // 数组元素为 null 时按字段错误拒绝（400），禁止解引用逸出 NPE 变 500。
        if (request == null) {
            throw new PermissionException(PermissionSystemErrors.INVALID_FIELD,
                    "grants", "grants: INVALID_ELEMENT");
        }
        return new GrantItem(request.functionId(), request.operationCode(),
                request.subject(), request.description());
    }

    private static CreateMenuCommand toCreateMenuCommand(CreateMenuReq request) {
        return request == null ? null
                : new CreateMenuCommand(request.parentId(), request.code(), request.name(), request.type(),
                        request.path(), request.redirect(), request.component(), request.icon(),
                        request.sortOrder(), request.hidden(), request.meta(), request.functionId(),
                        request.operationCode(), request.description());
    }

    private static UpdateMenuCommand toUpdateMenuCommand(UpdateMenuReq request) {
        return request == null ? null
                : new UpdateMenuCommand(request.parentId(), request.name(), request.type(), request.path(),
                        request.redirect(), request.component(), request.icon(), request.sortOrder(),
                        request.hidden(), request.meta(), request.functionId(), request.operationCode(),
                        request.description());
    }

    // 库读模型在此一一映射为宿主 Resp，雪花 ID 注解随 Resp 保留，保证线格式不变。
    private static RoleResp toRoleResp(RoleView view) {
        return new RoleResp(view.id(), view.systemId(), view.code(), view.name(), view.description(),
                view.enabled(), view.createdAt(), view.updatedAt());
    }

    private static RoleDetailResp toRoleDetailResp(RoleDetailView view) {
        return new RoleDetailResp(view.id(), view.systemId(), view.code(), view.name(), view.description(),
                view.enabled(), view.createdAt(), view.updatedAt(),
                view.dicts() == null ? java.util.Map.of() : view.dicts());
    }

    private static FunctionResp toFunctionResp(FunctionView view) {
        List<FunctionOperationResp> operations = view.operations() == null ? List.of()
                : view.operations().stream()
                        .map(op -> new FunctionOperationResp(op.code(), op.name(), op.endpoint())).toList();
        return new FunctionResp(view.id(), view.systemId(), view.code(), view.name(), view.description(),
                operations, view.enabled(), view.deleted(), view.createdAt(), view.updatedAt());
    }

    private static GrantResp toGrantResp(GrantView view) {
        return new GrantResp(view.id(), view.systemId(), view.functionId(), view.functionCode(),
                view.operationCode(), view.subject(), view.description(), view.createdAt(), view.updatedAt());
    }

    private static MenuResp toMenuResp(MenuView view) {
        return new MenuResp(view.id(), view.systemId(), view.parentId(), view.code(), view.name(), view.type(),
                view.path(), view.redirect(), view.component(), view.icon(), view.sortOrder(), view.hidden(),
                view.meta(), view.functionId(), view.operationCode(), view.description(), view.deleted(),
                view.createdAt(), view.updatedAt());
    }

    private static PermissionPreviewResp toPreviewResp(PermissionPreview preview) {
        List<AllowedOperationResp> operations = preview.operations() == null ? List.of()
                : preview.operations().stream()
                        .map(op -> new AllowedOperationResp(op.functionCode(), op.operationCode())).toList();
        List<MenuTreeResp> menus = preview.menus() == null ? List.of()
                : preview.menus().stream().map(MenuTreeResp::from).toList();
        return new PermissionPreviewResp(preview.systemId(), preview.employeeNo(),
                preview.subjects(), operations, menus);
    }
}
