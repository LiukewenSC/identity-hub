package com.cu.identityhub.plugin.authentication.core.model;

/**
 * 认证源的交互类型：决定登录页如何发起该认证源的认证。
 *
 * @author kewen
 * @since 2026-09-25
 */
public enum AuthType {
    /** 内联认证：登录页直接渲染表单（如密码），提交到 begin_auth 获取 traceId。 */
    INLINE,
    /** 跳转认证：重定向到外部 IdP（如 OIDC），认证完成后回调登录页。 */
    REDIRECT
}
