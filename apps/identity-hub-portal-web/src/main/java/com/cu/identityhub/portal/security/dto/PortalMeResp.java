package com.cu.identityhub.portal.security.dto;

/**
 * 当前门户登录人：只暴露工号与展示名，不包含任何令牌材料。
 *
 * @param sub 登录人 subject（工号）
 * @param name 登录人展示名
 * @author kewen
 * @since 2026-12-11
 */
public record PortalMeResp(String sub, String name) {
}
