package com.cu.identityhub.kernel.login.api.dto;

import java.util.List;

/**
 * 第一步认证源列表响应。
 *
 * @param appSecurityLevel 应用安全等级，当前固定为 5
 * @param items            认证源列表，按 display_order 排序
 * @author kewen
 * @since 2026-09-25
 */
public record ListAuthResp(int appSecurityLevel, List<AuthInfoResp> items) {
}
