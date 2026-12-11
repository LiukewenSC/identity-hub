package com.cu.identityhub.admin.security.dto;

/**
 * 当前管理端登录人：定位到人只暴露工号与展示名，不包含任何令牌材料。
 *
 * @param sub 登录人 subject（工号）
 * @param name 登录人展示名
 * @author kewen
 * @since 2026-12-11
 */
public record AdminMeResp(String sub, String name) {
}
