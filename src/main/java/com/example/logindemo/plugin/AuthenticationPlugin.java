package com.example.logindemo.plugin;

import com.example.logindemo.model.AuthType;
import com.example.logindemo.model.EnterpriseAuth;

/**
 * 认证源插件核心 SPI：所有认证方式（密码、OIDC、OTP 等）都实现该接口，
 * 主登录流程只通过该 SPI 与 traceId 同插件交互。
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface AuthenticationPlugin {

    /** 插件类型 ID，例如 system_plugin_password。 */
    String authenticationPluginId();

    /** 界面展示名称。 */
    String displayName();

    /** 交互类型：INLINE 在登录页内联渲染表单，REDIRECT 跳转外部 IdP。 */
    AuthType authType();

    /** 为 begin_auth 构造认证入口 URL。 */
    String buildAuthUrl(EnterpriseAuth enterpriseAuth, String traceId, String redirectUri);

    /** 是否支持第一步认证，默认支持。 */
    default boolean supportFirstAuth() {
        return true;
    }

    /** 是否支持第二步认证（2FA），默认不支持。 */
    default boolean supportSecondAuth() {
        return false;
    }
}
