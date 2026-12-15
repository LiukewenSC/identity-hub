package com.cu.identityhub.admin.security.dto;

import com.cu.identityhub.admin.permission.dto.AllowedOperationResp;
import com.cu.identityhub.admin.permission.dto.MenuTreeResp;
import java.util.List;

/**
 * 当前管理端登录人的内置系统权限：允许的功能操作集合与可见菜单树，供侧栏渲染、路由守卫与按钮显隐。
 *
 * @param operations 允许的 (功能, 操作) 集合
 * @param menus      按授权过滤后的菜单树（含 BUTTON 节点）
 * @author kewen
 * @since 2026-12-15
 */
public record AdminMyPermissionsResp(List<AllowedOperationResp> operations, List<MenuTreeResp> menus) {
}
