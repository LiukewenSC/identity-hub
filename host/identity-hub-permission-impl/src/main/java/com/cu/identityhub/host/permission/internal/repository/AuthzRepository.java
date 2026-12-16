package com.cu.identityhub.host.permission.internal.repository;

import com.cu.identityhub.host.permission.CreateFunctionCommand;
import com.cu.identityhub.host.permission.CreatePermissionSystemCommand;
import com.cu.identityhub.host.permission.CreateRoleCommand;
import com.cu.identityhub.host.permission.FunctionView;
import com.cu.identityhub.host.permission.GrantView;
import com.cu.identityhub.host.permission.MenuView;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.permission.RoleView;

import java.util.List;
import java.util.Optional;

/**
 * 授权持久化仓储：Entity 与 Mapper 只在本包内部使用，对外返回只读视图。
 *
 * @author kewen
 * @since 2026-12-10
 */
public interface AuthzRepository {

    /** 返回全部权限系统。 */
    List<PermissionSystemView> listPermissionSystems();

    /** 按 ID 查询权限系统。 */
    Optional<PermissionSystemView> findPermissionSystem(long systemId);

    /** 按 code 查询权限系统。 */
    Optional<PermissionSystemView> findPermissionSystemByCode(String code);

    /** 查询内置权限系统。 */
    Optional<PermissionSystemView> findBuiltinPermissionSystem();

    /** 权限系统 code 是否存在。 */
    boolean existsPermissionSystemCode(String code);

    /** 插入权限系统。 */
    PermissionSystemView insertPermissionSystem(CreatePermissionSystemCommand command);

    /** 更新权限系统名称、描述和启用状态。 */
    void updatePermissionSystem(long systemId, String name, String description, boolean enabled);

    /** 删除权限系统。 */
    void deletePermissionSystem(long systemId);

    /** 返回权限系统下的角色。 */
    List<RoleView> listRoles(long systemId);

    /** 按 ID 查询角色。 */
    Optional<RoleView> findRole(long systemId, long roleId);

    /** 按 code 查询角色。 */
    Optional<RoleView> findRoleByCode(long systemId, String code);

    /** 角色 code 是否存在。 */
    boolean existsRoleCode(long systemId, String code);

    /** 插入角色。 */
    RoleView insertRole(long systemId, CreateRoleCommand command);

    /** 更新角色名称、描述和启用状态。 */
    void updateRole(long systemId, long roleId, String name, String description, boolean enabled);

    /** 删除角色。 */
    void deleteRole(long systemId, long roleId);

    /** 返回用户的角色。 */
    List<RoleView> listUserRoles(long systemId, long userId);

    /** 返回持有指定角色的用户 ID 集合。 */
    List<Long> listUserIdsByRole(long systemId, long roleId);

    /** 同上但加行级锁（FOR UPDATE），供最后持有者守卫串行化并发移除。 */
    List<Long> listUserIdsByRoleForUpdate(long systemId, long roleId);

    /** 锁定角色行（FOR UPDATE），供最后持有者守卫串行化并发变更。 */
    void lockRoleRow(long roleId);

    /** 锁定权限系统行（FOR UPDATE），供菜单层级校验串行化同系统菜单变更；须在事务内作为首条读执行。 */
    void lockPermissionSystemRow(long systemId);

    /** 删除用户在权限系统下的全部角色关系。 */
    void deleteUserRoles(long systemId, long userId);

    /** 删除某角色在权限系统下的全部用户关系。 */
    void deleteUserRolesByRole(long systemId, long roleId);

    /** 插入用户角色关系。 */
    void insertUserRole(long systemId, long userId, long roleId);

    /** 返回功能资源。 */
    List<FunctionView> listFunctions(long systemId, boolean includeDeleted);

    /** 按 ID 查询功能。 */
    Optional<FunctionView> findFunction(long systemId, long functionId);

    /** 按 code 查询功能。 */
    Optional<FunctionView> findFunctionByCode(long systemId, String code);

    /** 功能 code 是否存在。 */
    boolean existsFunctionCode(long systemId, String code);

    /** 插入功能。 */
    FunctionView insertFunction(long systemId, CreateFunctionCommand command, String operationsJson);

    /** 更新功能名称、描述、操作目录和启用状态。 */
    void updateFunction(long systemId, long functionId, String name, String description,
                        String operationsJson, boolean enabled);

    /** 切换功能启用状态。 */
    void setFunctionEnabled(long systemId, long functionId, boolean enabled);

    /** 软删除功能。 */
    void softDeleteFunction(long systemId, long functionId);

    /** 查询授权。 */
    List<GrantView> listGrants(long systemId, Long functionId, Long roleId);

    /** 按 ID 查询授权。 */
    Optional<GrantView> findGrant(long systemId, long grantId);

    /** 授权三元组是否存在。 */
    boolean existsGrant(long systemId, long functionId, String operationCode, String subject);

    /** 插入授权。 */
    GrantView insertGrant(long systemId, long functionId, String operationCode,
                          String subject, String description);

    /** 删除授权。 */
    void deleteGrant(long systemId, long grantId);

    /** 删除某主体的全部授权。 */
    void deleteGrantsBySubject(long systemId, String subject);

    /** 统计某主体的授权数量。 */
    long countGrantsBySubject(long systemId, String subject);

    /** 统计某功能的授权数量。 */
    long countGrantsByFunction(long systemId, long functionId);

    /** 返回菜单列表。 */
    List<MenuView> listMenus(long systemId, boolean includeDeleted);

    /** 按 ID 查询菜单。 */
    Optional<MenuView> findMenu(long systemId, long menuId);

    /** 按 code 查询菜单。 */
    Optional<MenuView> findMenuByCode(long systemId, String code);

    /** 菜单 code 是否存在。 */
    boolean existsMenuCode(long systemId, String code);

    /** 菜单是否存在子节点。 */
    boolean hasMenuChildren(long systemId, long menuId);

    /** 插入菜单。 */
    MenuView insertMenu(MenuView view);

    /** 更新菜单。 */
    void updateMenu(MenuView view);

    /** 软删除菜单。 */
    void softDeleteMenu(long systemId, long menuId);
}
