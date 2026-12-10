package com.cu.sso.server.admin.permission;

import com.cu.sso.permission.AddGrantCommand;
import com.cu.sso.permission.CreateFunctionCommand;
import com.cu.sso.permission.CreateMenuCommand;
import com.cu.sso.permission.CreatePermissionSystemCommand;
import com.cu.sso.permission.CreateRoleCommand;
import com.cu.sso.permission.FunctionService;
import com.cu.sso.permission.FunctionView;
import com.cu.sso.permission.GrantService;
import com.cu.sso.permission.GrantView;
import com.cu.sso.permission.MenuService;
import com.cu.sso.permission.MenuNode;
import com.cu.sso.permission.MenuView;
import com.cu.sso.permission.PermissionEvaluationService;
import com.cu.sso.permission.PermissionException;
import com.cu.sso.permission.PermissionPreview;
import com.cu.sso.permission.PermissionSystemErrors;
import com.cu.sso.permission.PermissionSystemView;
import com.cu.sso.permission.RoleService;
import com.cu.sso.permission.RoleView;
import com.cu.sso.permission.UpdateFunctionCommand;
import com.cu.sso.permission.UpdateMenuCommand;
import com.cu.sso.permission.UpdatePermissionSystemCommand;
import com.cu.sso.permission.UpdateRoleCommand;
import com.cu.sso.server.admin.permission.dto.ReplaceRoleGrantsRequest;
import com.cu.sso.server.admin.permission.dto.ReplaceUserRolesRequest;
import com.cu.sso.server.admin.permission.dto.SetEnabledRequest;
import com.cu.sso.server.web.api.ApiResult;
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
 * 所有请求由 AdminTokenFilter 保护。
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
    public ApiResult<List<PermissionSystemView>> list() {
        return ApiResult.ok(systemService.list());
    }

    /** 创建权限系统。 */
    @PostMapping
    public ApiResult<PermissionSystemView> create(@RequestBody CreatePermissionSystemCommand command) {
        return ApiResult.ok(systemService.create(command));
    }

    /** 查询权限系统详情。 */
    @GetMapping("/{systemId}")
    public ApiResult<PermissionSystemView> get(@PathVariable long systemId) {
        return ApiResult.ok(systemService.get(systemId));
    }

    /** 修改权限系统名称和描述。 */
    @PutMapping("/{systemId}")
    public ApiResult<PermissionSystemView> update(@PathVariable long systemId,
                                                  @RequestBody UpdatePermissionSystemCommand command) {
        return ApiResult.ok(systemService.update(systemId, command));
    }

    /** 启用或禁用权限系统。 */
    @PatchMapping("/{systemId}/enabled")
    public ApiResult<PermissionSystemView> setEnabled(@PathVariable long systemId,
                                                      @RequestBody SetEnabledRequest request) {
        return ApiResult.ok(systemService.setEnabled(systemId, requireEnabled(request)));
    }

    /** 删除权限系统；仍被应用或授权数据引用时拒绝。 */
    @DeleteMapping("/{systemId}")
    public ApiResult<Void> delete(@PathVariable long systemId) {
        systemService.delete(systemId);
        return ApiResult.ok();
    }

    /** 返回权限系统下的角色。 */
    @GetMapping("/{systemId}/roles")
    public ApiResult<List<RoleView>> listRoles(@PathVariable long systemId) {
        return ApiResult.ok(roleService.list(systemId));
    }

    /** 创建角色。 */
    @PostMapping("/{systemId}/roles")
    public ApiResult<RoleView> createRole(@PathVariable long systemId,
                                          @RequestBody CreateRoleCommand command) {
        return ApiResult.ok(roleService.create(systemId, command));
    }

    /** 查询角色详情。 */
    @GetMapping("/{systemId}/roles/{roleId}")
    public ApiResult<RoleView> getRole(@PathVariable long systemId, @PathVariable long roleId) {
        return ApiResult.ok(roleService.get(systemId, roleId));
    }

    /** 修改角色名称和描述。 */
    @PutMapping("/{systemId}/roles/{roleId}")
    public ApiResult<RoleView> updateRole(@PathVariable long systemId, @PathVariable long roleId,
                                          @RequestBody UpdateRoleCommand command) {
        return ApiResult.ok(roleService.update(systemId, roleId, command));
    }

    /** 启用或禁用角色。 */
    @PatchMapping("/{systemId}/roles/{roleId}/enabled")
    public ApiResult<RoleView> setRoleEnabled(@PathVariable long systemId, @PathVariable long roleId,
                                              @RequestBody SetEnabledRequest request) {
        return ApiResult.ok(roleService.setEnabled(systemId, roleId, requireEnabled(request)));
    }

    /** 删除角色；仍被授权引用时拒绝。 */
    @DeleteMapping("/{systemId}/roles/{roleId}")
    public ApiResult<Void> deleteRole(@PathVariable long systemId, @PathVariable long roleId) {
        roleService.delete(systemId, roleId);
        return ApiResult.ok();
    }

    /** 返回用户在权限系统下的角色。 */
    @GetMapping("/{systemId}/users/{userId}/roles")
    public ApiResult<List<RoleView>> listUserRoles(@PathVariable long systemId, @PathVariable long userId) {
        return ApiResult.ok(roleService.listUserRoles(systemId, userId));
    }

    /** 批量替换用户在权限系统下的角色。 */
    @PutMapping("/{systemId}/users/{userId}/roles")
    public ApiResult<List<RoleView>> replaceUserRoles(@PathVariable long systemId, @PathVariable long userId,
                                                      @RequestBody ReplaceUserRolesRequest request) {
        return ApiResult.ok(roleService.replaceUserRoles(systemId, userId,
                request == null ? List.of() : request.roleIds()));
    }

    /** 返回功能资源。 */
    @GetMapping("/{systemId}/functions")
    public ApiResult<List<FunctionView>> listFunctions(@PathVariable long systemId,
                                                       @RequestParam(defaultValue = "false") boolean includeDeleted) {
        return ApiResult.ok(functionService.list(systemId, includeDeleted));
    }

    /** 创建功能资源。 */
    @PostMapping("/{systemId}/functions")
    public ApiResult<FunctionView> createFunction(@PathVariable long systemId,
                                                  @RequestBody CreateFunctionCommand command) {
        return ApiResult.ok(functionService.create(systemId, command));
    }

    /** 查询功能详情。 */
    @GetMapping("/{systemId}/functions/{functionId}")
    public ApiResult<FunctionView> getFunction(@PathVariable long systemId, @PathVariable long functionId) {
        return ApiResult.ok(functionService.get(systemId, functionId));
    }

    /** 修改功能名称、描述和操作目录。 */
    @PutMapping("/{systemId}/functions/{functionId}")
    public ApiResult<FunctionView> updateFunction(@PathVariable long systemId, @PathVariable long functionId,
                                                  @RequestBody UpdateFunctionCommand command) {
        return ApiResult.ok(functionService.update(systemId, functionId, command));
    }

    /** 启用或禁用功能。 */
    @PatchMapping("/{systemId}/functions/{functionId}/enabled")
    public ApiResult<FunctionView> setFunctionEnabled(@PathVariable long systemId, @PathVariable long functionId,
                                                      @RequestBody SetEnabledRequest request) {
        return ApiResult.ok(functionService.setEnabled(systemId, functionId, requireEnabled(request)));
    }

    /** 软删除功能。 */
    @DeleteMapping("/{systemId}/functions/{functionId}")
    public ApiResult<Void> deleteFunction(@PathVariable long systemId, @PathVariable long functionId) {
        functionService.delete(systemId, functionId);
        return ApiResult.ok();
    }

    /** 查询授权；functionId 和 roleId 均可选。 */
    @GetMapping("/{systemId}/grants")
    public ApiResult<List<GrantView>> listGrants(@PathVariable long systemId,
                                                 @RequestParam(required = false) Long functionId,
                                                 @RequestParam(required = false) Long roleId) {
        return ApiResult.ok(grantService.list(systemId, functionId, roleId));
    }

    /** 新增一条授权。 */
    @PostMapping("/{systemId}/grants")
    public ApiResult<GrantView> addGrant(@PathVariable long systemId,
                                         @RequestBody AddGrantCommand command) {
        return ApiResult.ok(grantService.add(systemId, command));
    }

    /** 删除一条授权。 */
    @DeleteMapping("/{systemId}/grants/{grantId}")
    public ApiResult<Void> deleteGrant(@PathVariable long systemId, @PathVariable long grantId) {
        grantService.delete(systemId, grantId);
        return ApiResult.ok();
    }

    /** 以传入集合替换某角色的全部授权。 */
    @PutMapping("/{systemId}/roles/{roleId}/grants")
    public ApiResult<List<GrantView>> replaceRoleGrants(@PathVariable long systemId, @PathVariable long roleId,
                                                        @RequestBody ReplaceRoleGrantsRequest request) {
        return ApiResult.ok(grantService.replaceRoleGrants(systemId, roleId,
                request == null ? List.of() : request.grants()));
    }

    /** 返回菜单列表。 */
    @GetMapping("/{systemId}/menus")
    public ApiResult<List<MenuView>> listMenus(@PathVariable long systemId,
                                               @RequestParam(defaultValue = "false") boolean includeDeleted) {
        return ApiResult.ok(menuService.list(systemId, includeDeleted));
    }

    /** 返回菜单树。 */
    @GetMapping("/{systemId}/menus/tree")
    public ApiResult<List<MenuNode>> menuTree(@PathVariable long systemId,
                                              @RequestParam(defaultValue = "false") boolean includeDeleted) {
        return ApiResult.ok(menuService.tree(systemId, includeDeleted));
    }

    /** 创建菜单。 */
    @PostMapping("/{systemId}/menus")
    public ApiResult<MenuView> createMenu(@PathVariable long systemId,
                                          @RequestBody CreateMenuCommand command) {
        return ApiResult.ok(menuService.create(systemId, command));
    }

    /** 查询菜单详情。 */
    @GetMapping("/{systemId}/menus/{menuId}")
    public ApiResult<MenuView> getMenu(@PathVariable long systemId, @PathVariable long menuId) {
        return ApiResult.ok(menuService.get(systemId, menuId));
    }

    /** 修改菜单。 */
    @PutMapping("/{systemId}/menus/{menuId}")
    public ApiResult<MenuView> updateMenu(@PathVariable long systemId, @PathVariable long menuId,
                                          @RequestBody UpdateMenuCommand command) {
        return ApiResult.ok(menuService.update(systemId, menuId, command));
    }

    /** 软删除菜单；存在子节点时拒绝。 */
    @DeleteMapping("/{systemId}/menus/{menuId}")
    public ApiResult<Void> deleteMenu(@PathVariable long systemId, @PathVariable long menuId) {
        menuService.delete(systemId, menuId);
        return ApiResult.ok();
    }

    /** 预览用户在权限系统下的主体、操作和菜单。 */
    @GetMapping("/{systemId}/preview")
    public ApiResult<PermissionPreview> preview(@PathVariable long systemId,
                                                @RequestParam String employeeNo) {
        return ApiResult.ok(evaluation.preview(systemId, employeeNo));
    }

    /** 按用户主键预览授权。 */
    @GetMapping("/{systemId}/preview/users/{userId}")
    public ApiResult<PermissionPreview> previewByUserId(@PathVariable long systemId,
                                                        @PathVariable long userId) {
        return ApiResult.ok(evaluation.previewByUserId(systemId, userId));
    }

    private boolean requireEnabled(SetEnabledRequest request) {
        if (request == null || request.enabled() == null) {
            throw new PermissionException(PermissionSystemErrors.INVALID_FIELD,
                    "enabled", "enabled: REQUIRED");
        }
        return request.enabled();
    }
}
