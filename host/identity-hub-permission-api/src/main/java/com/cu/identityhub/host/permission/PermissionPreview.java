package com.cu.identityhub.host.permission;

import com.cu.identityhub.core.json.JsonLongString;

import java.util.List;

/**
 * 授权预览：用户主体、允许的操作集合和过滤后的菜单树。
 *
 * @param systemId   权限系统 ID
 * @param employeeNo 用户工号
 * @param subjects   用户主体表达式
 * @param operations 允许的操用集合
 * @param menus      过滤后的菜单树
 * @author kewen
 * @since 2026-12-10
 */
public record PermissionPreview(
        @JsonLongString long systemId,
        String employeeNo,
        List<String> subjects,
        List<AllowedOperation> operations,
        List<MenuNode> menus) {
}
