package com.cu.identityhub.plugin.application.core.model;

/**
 * 登出校验所需的宿主会话事实视图（宿主→插件方向）：插件据此判断请求归属与是否可静默终止，
 * 不接触 Cookie 名、会话存储等宿主细节。
 *
 * @param currentUserId     当前浏览器登录会话的用户数字 ID；无会话时为空（插件只用它经用户目录换算本协议主体标识，不写入对外声明）
 * @param currentSessionId  当前登录会话标识（宿主登录会话 ID）；无会话时为空（OIDC 将来 sid 比对、SAML SessionIndex 比对用）
 * @param issuer            当前请求的 OP issuer（与 discovery 同源推导），供校验凭据签发方
 * @param httpMethod        登出请求方法（GET/POST，大写）；协议绑定解码按此选择（如 SAML 的 Redirect/POST 绑定）
 * @param confirmed         用户已在宿主确认页明确确认登出（确认页提交后为 true，首轮请求为 false）
 * @author kewen
 * @since 2026-12-12
 */
public record LogoutSessionView(Long currentUserId,
                                String currentSessionId,
                                String issuer,
                                String httpMethod,
                                boolean confirmed) {

    /** 规范化请求方法：缺失时按 GET 处理，统一大写便于插件按绑定分派。 */
    public LogoutSessionView {
        httpMethod = httpMethod == null || httpMethod.isBlank()
                ? "GET"
                : httpMethod.trim().toUpperCase(java.util.Locale.ROOT);
    }
}
