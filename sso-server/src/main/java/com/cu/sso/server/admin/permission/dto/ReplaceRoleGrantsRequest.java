package com.cu.sso.server.admin.permission.dto;

import com.cu.sso.permission.GrantItem;

import java.util.List;

/**
 * 批量替换角色授权的请求。
 *
 * @param grants 目标授权集合
 * @author kewen
 * @since 2026-12-10
 */
public record ReplaceRoleGrantsRequest(List<GrantItem> grants) {
}
