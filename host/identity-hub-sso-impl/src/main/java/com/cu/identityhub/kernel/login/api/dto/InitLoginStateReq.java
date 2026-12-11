package com.cu.identityhub.kernel.login.api.dto;

/**
 * 初始化登录态的请求体：spCode 可选。
 *
 * @param spCode SSO 启动方加密载荷，为空时初始化将被拒绝（登录必须从应用授权进入）
 * @author kewen
 * @since 2026-09-25
 */
public record InitLoginStateReq(String spCode) {
}
