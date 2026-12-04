package com.example.logindemo.plugin.impl;

import com.example.logindemo.model.AuthType;
import com.example.logindemo.plugin.AuthenticationPlugin;
import org.springframework.stereotype.Component;

/**
 * Mock OIDC authentication plugin (proves extensibility).
 * In a real system, this would redirect to an external OIDC IdP.
 * The callback would then update the AuthTrace with user identity.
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
        // Redirect to a mock OIDC authorization endpoint.
        // In a real system, this would be an external IdP URL.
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
