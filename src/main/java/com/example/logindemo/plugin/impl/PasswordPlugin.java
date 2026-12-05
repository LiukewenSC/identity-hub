package com.example.logindemo.plugin.impl;

import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import com.example.logindemo.model.AuthTrace;
import com.example.logindemo.model.AuthType;
import com.example.logindemo.model.EnterpriseAuth;
import com.example.logindemo.model.TraceStatus;
import com.example.logindemo.plugin.AuthRequest;
import com.example.logindemo.plugin.AuthResult;
import com.example.logindemo.plugin.InlineAuthenticationPlugin;
import com.example.logindemo.plugin.PasswordValidateResult;
import com.example.logindemo.plugin.PasswordValidationService;
import com.example.logindemo.repository.AuthTraceRepository;
import org.springframework.stereotype.Component;

/**
 * 内置密码认证插件：把实际凭据校验委托给 PasswordValidationService（宿主 SPI），
 * 然后把认证结果写回 AuthTrace。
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
    public String authenticationPluginId() {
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
    public String buildAuthUrl(EnterpriseAuth enterpriseAuth, String traceId, String redirectUri) {
        // 内联插件返回前端密码表单的地址；
        // 前端渲染密码表单后 POST 到 validate_password 端点。
        return "/frontend/login/#/password?traceId=" + traceId
                + "&enterpriseAuthId=" + enterpriseAuth.getEnterpriseAuthId();
    }

    /** 委托宿主 SPI 校验密码；成功时把用户身份写回 AuthTrace，失败返回错误码。 */
    @Override
    public AuthResult authenticate(AuthRequest request) {
        // 只允许密码插件的 PENDING 轨迹进入凭据校验，防止误用 OIDC 或其他认证源的 trace。
        AuthTrace trace = authTraceRepository.findById(request.getTraceId())
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_TRACE_ID_EXPIRED));
        if (!authenticationPluginId().equals(trace.getAuthenticationPluginId())
                || !request.getEnterpriseAuth().getEnterpriseAuthId().equals(trace.getEnterpriseAuthId())
                || trace.getStatus() != TraceStatus.PENDING) {
            return AuthResult.failure(ErrorCode.LOGIN_TRACE_ID_EXPIRED.getCode(),
                    "Invalid authentication trace");
        }

        // 1. 委托宿主 SPI 做实际密码校验
        PasswordValidateResult result = passwordValidationService.validatePassword(
                request.getUsername(), request.getPassword());

        if (!result.isSuccess()) {
            // 密码错误只返回认证结果，不把失败身份写入轨迹，也不推进登录流程。
            return AuthResult.failure(result.getErrorCode(), "Authentication failed");
        }

        // 2. 成功后把用户身份写回认证轨迹；finish_first_auth 随后核验并一次性消费它。
        int updated = authTraceRepository.updateAuthResult(
                request.getTraceId(),
                result.getUsername(),
                result.getUserUuid(),
                result.getDisplayName(),
                null,
                true
        );
        if (updated != 1) {
            return AuthResult.failure(ErrorCode.AUTHENTICATION_FAILED.getCode(), "Authentication failed");
        }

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
