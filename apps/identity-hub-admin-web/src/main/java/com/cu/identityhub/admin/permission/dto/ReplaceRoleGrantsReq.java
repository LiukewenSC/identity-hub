package com.cu.identityhub.admin.permission.dto;

import java.util.List;

/**
 * 批量替换角色授权的请求。
 *
 * @param grants 目标授权集合
 * @author kewen
 * @since 2026-12-10
 */
public record ReplaceRoleGrantsReq(List<GrantItemReq> grants) {
}
