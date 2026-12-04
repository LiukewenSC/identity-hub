package com.example.logindemo.plugin;

/**
 * 内联认证插件扩展 SPI：插件在后端直接校验凭据，
 * 而不是跳转到外部认证源完成认证。
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface InlineAuthenticationPlugin extends AuthenticationPlugin {

    /**
     * 用请求携带的凭据认证用户；成功后插件必须把用户身份信息写入 AuthTrace。
     *
     * @param request 包含 traceId 与凭据等
     * @return 认证结果
     */
    AuthResult authenticate(AuthRequest request);
}
