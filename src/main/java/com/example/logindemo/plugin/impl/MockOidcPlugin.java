package com.example.logindemo.plugin.impl;

import com.example.logindemo.model.AuthType;
import com.example.logindemo.plugin.AuthenticationPlugin;
import org.springframework.stereotype.Component;

/**
 * Mock OIDC 认证插件（用于证明插件机制的可扩展性）。
 * 真实系统中这里会跳转外部 OIDC IdP，回调后再把用户身份写入 AuthTrace。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Component
public class MockOidcPlugin implements AuthenticationPlugin {

    @Override
    public String authId() {
        return "system_plugin_mock_oidc";
    }

    @Override
    public String displayName() {
        return "Mock OIDC Login";
    }

    @Override
    public AuthType authType() {
        return AuthType.REDIRECT;
    }

    @Override
    public String buildAuthUrl(String traceId, String enterpriseAuthId, String redirectUri) {
        // 插件只负责把用户送到 Mock 授权页；实际身份回写由 mock_oidc_login 控制器完成。
        return "/frontend/login/#/mock-oidc-callback?traceId=" + traceId
                + "&enterpriseAuthId=" + enterpriseAuthId;
    }

    @Override
    public boolean supportFirstAuth() {
        return true;
    }

    @Override
    public boolean supportSecondAuth() {
        return true;
    }
}
