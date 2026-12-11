package com.cu.identityhub.admin.permission.dto;

import com.cu.identityhub.core.json.JsonLongString;

import java.util.List;

/**
 * 授权预览响应：用户在权限系统下的主体、操作和菜单。
 *
 * @param systemId   权限系统 ID
 * @param employeeNo 用户工号
 * @param subjects   全部主体表达式
 * @param operations 允许操作集合
 * @param menus      过滤后菜单树
 * @author kewen
 * @since 2026-12-10
 */
public record PermissionPreviewResp(
        @JsonLongString long systemId,
        String employeeNo,
        List<String> subjects,
        List<AllowedOperationResp> operations,
        List<MenuTreeResp> menus) {
}
