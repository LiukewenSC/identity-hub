package com.example.logindemo.plugin.impl;

import com.example.logindemo.model.AuthType;
import com.example.logindemo.plugin.AuthRequest;
import com.example.logindemo.plugin.AuthResult;
import com.example.logindemo.plugin.InlineAuthenticationPlugin;
import com.example.logindemo.plugin.PasswordValidateResult;
import com.example.logindemo.plugin.PasswordValidationService;
import com.example.logindemo.repository.AuthTraceRepository;
import org.springframework.stereotype.Component;

/**
 * Built-in password authentication plugin.
 * Delegates actual credential verification to PasswordValidationService (host SPI),
 * then updates the AuthTrace with the authentication result.
 *
 * @author kewen
 * @since 2026-09-25
 */
@Component
public class PasswordPlugin implements InlineAuthenticationPlugin {

    /** 宿主提供的密码校验 SPI。 */
    private final PasswordValidationService passwordValidationService;

    /** 认证轨迹仓储，认证成功后回写用户身份。 */
    private final AuthTraceRepository authTraceRepository;

    public PasswordPlugin(PasswordValidationService passwordValidationService,
                          AuthTraceRepository authTraceRepository) {
        this.passwordValidationService = passwordValidationService;
        this.authTraceRepository = authTraceRepository;
    }

    @Override
    public String authId() {
        return "system_plugin_password";
    }

    @Override
    public String displayName() {
        return "Password Login";
    }

    @Override
    public AuthType authType() {
        return AuthType.INLINE;
    }

    @Override
    public String buildAuthUrl(String traceId, String enterpriseAuthId, String redirectUri) {
        // For inline plugins, return a URL to the frontend password form.
        // The frontend will render a password form and POST to validate_password endpoint.
        return "/frontend/login/#/password?traceId=" + traceId
                + "&enterpriseAuthId=" + enterpriseAuthId;
    }

    /** 委托宿主 SPI 校验密码；成功时把用户身份写回 AuthTrace，失败返回错误码。 */
    @Override
    public AuthResult authenticate(AuthRequest request) {
        // 1. Delegate to host SPI for actual password validation
        PasswordValidateResult result = passwordValidationService.validatePassword(
                request.getUsername(), request.getPassword());

        if (!result.isSuccess()) {
            return AuthResult.failure(result.getErrorCode(), "Authentication failed");
        }

        // 2. On success, update the trace with user identity
        authTraceRepository.updateAuthResult(
                request.getTraceId(),
                result.getUsername(),
                result.getUserUuid(),
                result.getDisplayName(),
                true
        );

        return AuthResult.success(result.getUsername(), result.getUserUuid(), result.getDisplayName());
    }

    @Override
    public boolean supportFirstAuth() {
        return true;
    }

    @Override
    public boolean supportSecondAuth() {
        return false;
    }
}
