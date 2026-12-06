package com.cu.sso.plugin.password;

import com.cu.sso.plugin.core.InlineAuthenticationPlugin;
import com.cu.sso.plugin.core.host.PasswordValidateResult;
import com.cu.sso.plugin.core.host.PasswordValidationService;
import com.cu.sso.plugin.core.model.AuthRequest;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.AuthenticationPluginInstanceView;
import com.cu.sso.plugin.core.model.AuthTraceView;
import com.cu.sso.plugin.core.model.AuthType;

/**
 * 内置密码认证插件：把实际凭据校验委托给宿主的 PasswordValidationService。
 * 插件不查认证轨迹、也不写认证轨迹；轨迹核验与身份回填都由宿主完成。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class PasswordPlugin implements InlineAuthenticationPlugin {

    /** 宿主提供的密码校验 SPI。 */
    private final PasswordValidationService passwordValidationService;

    public PasswordPlugin(PasswordValidationService passwordValidationService) {
        this.passwordValidationService = passwordValidationService;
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
    public String buildAuthUrl(AuthenticationPluginInstanceView instanceView, String traceId, String redirectUri) {
        // 内联插件返回前端密码表单的地址；
        // 前端渲染密码表单后 POST 到 validate_password 端点。
        return "/frontend/login/#/password?traceId=" + traceId
                + "&authenticationPluginInstanceId=" + instanceView.getAuthenticationPluginInstanceId();
    }

    /** 委托宿主 SPI 校验凭据；成功返回身份，失败转述宿主给出的错误码。 */
    @Override
    public AuthResult authenticate(AuthRequest request, AuthTraceView trace) {
        PasswordValidateResult result = passwordValidationService.validatePassword(
                request.getUsername(), request.getPassword());
        if (!result.isSuccess()) {
            // 密码错误只返回认证结果，不推进登录流程。
            return AuthResult.failure(result.getErrorCode(), "Authentication failed");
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
