package com.example.logindemo.plugin;

import com.example.logindemo.model.AuthType;

/**
 * Core SPI for authentication source plugins.
 * All authentication methods (password, OIDC, OTP, etc.) must implement this interface.
 * The main login flow only interacts with plugins through this SPI and traceId.
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface AuthenticationPlugin {

    /** Plugin type ID, e.g. "system_plugin_password" */
    String authId();

    /** Display name for UI */
    String displayName();

    /** INLINE (renders form in login page) or REDIRECT (redirects to external IdP) */
    AuthType authType();

    /** Security level (higher = more secure), default 5 */
    default int securityLevel() {
        return 5;
    }

    /** Build the authentication entry URL for begin_auth */
    String buildAuthUrl(String traceId, String enterpriseAuthId, String redirectUri);

    /** Whether this plugin supports first-step authentication */
    default boolean supportFirstAuth() {
        return true;
    }

    /** Whether this plugin supports second-step (2FA) authentication */
    default boolean supportSecondAuth() {
        return false;
    }
}
