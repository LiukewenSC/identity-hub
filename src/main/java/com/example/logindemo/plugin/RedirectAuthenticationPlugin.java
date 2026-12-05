package com.example.logindemo.plugin;

/**
 * 跳转型认证插件 SPI：OIDC、SAML 等外部 IdP 认证统一实现该接口。
 *
 * @author kewen
 * @since 2026-12-05
 */
public interface RedirectAuthenticationPlugin extends AuthenticationPlugin {

    /** 验证协议回调并将认证结果回填到对应 trace。 */
    AuthResult handleCallback(RedirectCallbackRequest request);
}
