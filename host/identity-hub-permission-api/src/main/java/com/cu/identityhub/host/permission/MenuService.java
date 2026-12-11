package com.cu.identityhub.host.permission;

import java.util.List;

/**
 * 菜单管理能力。
 *
 * @author kewen
 * @since 2026-12-10
 */
public interface MenuService {

    /** 返回权限系统下的菜单列表。 */
    List<MenuView> list(long systemId, boolean includeDeleted);

    /** 返回权限系统下的菜单树。 */
    List<MenuNode> tree(long systemId, boolean includeDeleted);

    /** 按 ID 查询菜单。 */
    MenuView get(long systemId, long menuId);

    /** 创建菜单。 */
    MenuView create(long systemId, CreateMenuCommand command);

    /** 修改菜单；code 不可修改。 */
    MenuView update(long systemId, long menuId, UpdateMenuCommand command);

    /** 软删除菜单；存在子节点时拒绝。 */
    void delete(long systemId, long menuId);
}
