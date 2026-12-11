package com.cu.identityhub.kernel.internalclient;

/**
 * 端内登录换码结果：会话凭据与登录人展示信息，令牌本身不向前端暴露。
 *
 * @param sessionId 新建的端内会话 ID
 * @param sub 登录人 subject（工号）
 * @param name 登录人展示名
 * @author kewen
 * @since 2026-12-11
 */
public record ExchangeResult(String sessionId, String sub, String name) {
}
