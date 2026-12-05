package com.example.logindemo.plugin;

import com.example.logindemo.model.AuthType;

/**
 * 跳转型认证插件 SPI：OIDC、SAML 等外部 IdP 认证统一实现该接口。
 *
 * @author kewen
 * @since 2026-12-05
 */
public interface RedirectAuthenticationPlugin extends AuthenticationPlugin {

    /** 协议回调使用的浏览器绑定 Cookie 名；无协议 Cookie 时返回 null。 */
    default String callbackCookieName() {
        return null;
    }
    @Override
    default AuthType authType() {
        return AuthType.REDIRECT;
    }
    /** 验证协议回调并将认证结果回填到对应 trace。 */
    AuthResult handleCallback(RedirectCallbackRequest request);
}
