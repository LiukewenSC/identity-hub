package com.cu.sso.server.login.api.dto;

/**
 * 初始化登录态的请求体：spCode 可选。
 *
 * @param spCode SSO 启动方加密载荷，为空时使用默认应用 demo_app
 * @author kewen
 * @since 2026-09-25
 */
public record InitLoginStateReq(String spCode) {
}
