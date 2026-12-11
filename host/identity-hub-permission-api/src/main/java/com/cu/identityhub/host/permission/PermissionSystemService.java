package com.cu.identityhub.host.permission;

import java.util.List;

/**
 * 权限系统管理能力：权限系统本身与内置系统解析。
 *
 * @author kewen
 * @since 2026-12-10
 */
public interface PermissionSystemService {

    /** 返回全部权限系统，内置系统排在前面。 */
    List<PermissionSystemView> list();

    /** 按 ID 查询权限系统。 */
    PermissionSystemView get(long systemId);

    /** 创建自定义权限系统。 */
    PermissionSystemView create(CreatePermissionSystemCommand command);

    /** 修改名称和描述；code 不可修改。 */
    PermissionSystemView update(long systemId, UpdatePermissionSystemCommand command);

    /** 启用或禁用权限系统；内置系统不可禁用。 */
    PermissionSystemView setEnabled(long systemId, boolean enabled);

    /** 删除权限系统；存在角色、功能、授权或菜单引用时拒绝。 */
    void delete(long systemId);

    /** 返回内置权限系统。 */
    PermissionSystemView findBuiltin();

    /** 校验权限系统可用于外部应用绑定。 */
    PermissionSystemView requireBindable(long systemId);

    /** 权限系统自身是否仍有角色、功能、授权或菜单引用。 */
    boolean hasOwnReferences(long systemId);
}
