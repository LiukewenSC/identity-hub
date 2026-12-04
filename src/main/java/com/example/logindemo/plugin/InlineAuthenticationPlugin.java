package com.example.logindemo.plugin;

/**
 * Extended SPI for inline authentication plugins.
 * These plugins handle credential validation directly in the backend,
 * rather than redirecting to an external provider.
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface InlineAuthenticationPlugin extends AuthenticationPlugin {

    /**
     * Authenticate the user with provided credentials.
     * On success, the plugin must update the AuthTrace with user identity info.
     *
     * @param request contains traceId, credentials, etc.
     * @return authentication result
     */
    AuthResult authenticate(AuthRequest request);
}
