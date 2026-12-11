package com.cu.identityhub.host.permission;

import java.util.List;

/**
 * 角色与用户角色管理能力。
 *
 * @author kewen
 * @since 2026-12-10
 */
public interface RoleService {

    /** 返回权限系统下的全部角色。 */
    List<RoleView> list(long systemId);

    /** 按 ID 查询角色。 */
    RoleView get(long systemId, long roleId);

    /** 创建角色。 */
    RoleView create(long systemId, CreateRoleCommand command);

    /** 修改角色名称和描述；code 不可修改。 */
    RoleView update(long systemId, long roleId, UpdateRoleCommand command);

    /** 启用或禁用角色。 */
    RoleView setEnabled(long systemId, long roleId, boolean enabled);

    /** 删除角色；仍被授权引用时拒绝。 */
    void delete(long systemId, long roleId);

    /** 返回用户在权限系统下的角色。 */
    List<RoleView> listUserRoles(long systemId, long userId);

    /** 批量替换用户在权限系统下的角色。 */
    List<RoleView> replaceUserRoles(long systemId, long userId, List<Long> roleIds);
}
