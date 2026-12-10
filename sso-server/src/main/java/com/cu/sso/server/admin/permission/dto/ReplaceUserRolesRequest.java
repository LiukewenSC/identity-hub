package com.cu.sso.server.admin.permission.dto;

import com.cu.sso.core.json.JsonLongString;

import java.util.List;

/**
 * 批量替换用户角色的请求。
 *
 * @param roleIds 目标角色 ID 列表
 * @author kewen
 * @since 2026-12-10
 */
public record ReplaceUserRolesRequest(@JsonLongString List<Long> roleIds) {
}
