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

    /** 按 ID 查询角色详情，包含 ROLE 类型有效字典值。 */
    RoleDetailView getDetail(long systemId, long roleId);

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

    /**
     * 判断用户是否为内置系统管理员角色（platform-admin）的最后一个有效持有者。
     *
     * <p>有效持有者指用户存在、已启用、未锁定、未归档且持有关系存在；计数为 1 且包含该用户时返回 true。
     * 供用户归档/锁定/禁用前的守卫调用。</p>
     *
     * @param userId 用户 ID
     * @return 是最后一个有效持有者返回 true
     */
    boolean isLastPlatformAdminHolder(long userId);
}
