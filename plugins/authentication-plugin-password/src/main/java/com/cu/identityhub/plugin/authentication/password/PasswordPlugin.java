package com.cu.identityhub.plugin.authentication.password;

import com.cu.identityhub.plugin.authentication.core.InlineAuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import com.cu.identityhub.plugin.authentication.core.host.AuthenticationFailureRecorder;
import com.cu.identityhub.plugin.authentication.core.host.LocalAccountLookup;
import com.cu.identityhub.plugin.authentication.core.host.PasswordVerifier;
import com.cu.identityhub.plugin.authentication.core.model.AuthRequest;
import com.cu.identityhub.plugin.authentication.core.model.AuthResult;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthTraceView;
import com.cu.identityhub.plugin.authentication.core.model.LocalAccountView;
import com.cu.identityhub.plugin.authentication.core.model.PasswordVerificationOutcome;

/**
 * 内置密码认证插件：通过宿主回调定位本地用户并完成口令校验，
 * 插件不接触密码哈希，账号与凭据状态判断在其内完成。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class PasswordPlugin implements InlineAuthenticationPlugin {

    /** 插件类型 ID。 */
    public static final String SYSTEM_PLUGIN_PASSWORD = "system_plugin_password";

    /** 本地账号查找回调。 */
    private final LocalAccountLookup accountLookup;

    /** 口令校验回调。 */
    private final PasswordVerifier passwordVerifier;

    /** 登录失败上报回调：口令不匹配且已定位用户时报告一次。 */
    private final AuthenticationFailureRecorder failureRecorder;

    public PasswordPlugin(LocalAccountLookup accountLookup, PasswordVerifier passwordVerifier,
                          AuthenticationFailureRecorder failureRecorder) {
        this.accountLookup = accountLookup;
        this.passwordVerifier = passwordVerifier;
        this.failureRecorder = failureRecorder;
    }

    @Override
    public String authenticationPluginId() {
        return SYSTEM_PLUGIN_PASSWORD;
    }

    @Override
    public String displayName() {
        return "Password Login";
    }

    @Override
    public String buildAuthUrl(AuthenticationPluginInstanceView instanceView, String traceId, String redirectUri) {
        // 内联插件返回前端密码表单的地址；
        // 前端渲染密码表单后 POST 到统一 authenticate 端点，由插件默认适配方法构造本请求。
        return "/frontend/login/#/password?traceId=" + traceId
                + "&authenticationPluginInstanceId=" + instanceView.authenticationPluginInstanceId();
    }

    /** 查用户、判状态、校验凭据；成功返回数字 ID 和工号。 */
    @Override
    public AuthResult authenticate(AuthRequest request, AuthTraceView trace) {
        LocalAccountView user = accountLookup.findByUsername(request.username()).orElse(null);
        if (user == null) {
            throw AuthenticationException.failed(AuthenticationPluginErrors.USER_NOT_FOUND);
        }
        if (user.locked() || user.temporarilyLocked()) {
            throw AuthenticationException.failed(AuthenticationPluginErrors.USER_IS_LOCKED);
        }
        if (!user.enabled()) {
            throw AuthenticationException.failed(AuthenticationPluginErrors.USER_IS_NOT_ENABLED);
        }
        if (user.archived()) {
            throw AuthenticationException.failed(AuthenticationPluginErrors.USER_IS_ARCHIVED);
        }

        PasswordVerificationOutcome outcome = passwordVerifier.verify(user.userId(), request.password());
        if (outcome == PasswordVerificationOutcome.CREDENTIAL_UNAVAILABLE) {
            throw AuthenticationException.failed(AuthenticationPluginErrors.USER_CREDENTIAL_DISABLED);
        }
        if (outcome == PasswordVerificationOutcome.PASSWORD_EXPIRED) {
            throw AuthenticationException.failed(AuthenticationPluginErrors.PASSWORD_EXPIRED);
        }
        if (outcome != PasswordVerificationOutcome.MATCHED) {
            // 只有已定位用户且口令不匹配才计入锁定计数；凭据缺失/过期不计。
            failureRecorder.recordFailure(user.userId());
            throw AuthenticationException.failed(AuthenticationPluginErrors.USER_ERROR_PASSWORD);
        }
        return AuthResult.success(user.username(), user.userId(), user.employeeNo(), user.displayName());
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
