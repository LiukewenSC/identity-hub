package com.cu.sso.plugin.password;

import com.cu.sso.plugin.core.InlineAuthenticationPlugin;
import com.cu.sso.plugin.core.exception.AuthenticationException;
import com.cu.sso.plugin.core.exception.AuthenticationPluginErrors;
import com.cu.sso.plugin.core.model.AuthRequest;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.AuthenticationPluginInstanceView;
import com.cu.sso.plugin.core.model.AuthTraceView;
import com.cu.sso.user.directory.PasswordCredential;
import com.cu.sso.user.directory.PasswordCredentialStore;
import com.cu.sso.user.directory.UserDirectory;
import com.cu.sso.user.directory.UserView;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 内置密码认证插件：通过 user-directory 定位本地用户、读取密码凭据，
 * 并在插件内完成账号状态、凭据状态和密码比对。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class PasswordPlugin implements InlineAuthenticationPlugin {

    /** 插件类型 ID。 */
    public static final String SYSTEM_PLUGIN_PASSWORD = "system_plugin_password";

    /** 用户身份目录。 */
    private final UserDirectory userDirectory;

    /** 密码凭据读取接口。 */
    private final PasswordCredentialStore passwordCredentialStore;

    /** Spring Security 密码编码器，默认由 user-directory 提供委托实现。 */
    private final PasswordEncoder passwordEncoder;

    public PasswordPlugin(UserDirectory userDirectory, PasswordCredentialStore passwordCredentialStore,
                          PasswordEncoder passwordEncoder) {
        this.userDirectory = userDirectory;
        this.passwordCredentialStore = passwordCredentialStore;
        this.passwordEncoder = passwordEncoder;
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
                + "&authenticationPluginInstanceId=" + instanceView.getAuthenticationPluginInstanceId();
    }

    /** 查用户、判状态、校验凭据开关和密码；成功返回数字 ID 和工号。 */
    @Override
    public AuthResult authenticate(AuthRequest request, AuthTraceView trace) {
        UserView user = userDirectory.findByUsername(request.getUsername()).orElse(null);
        if (user == null) {
            throw AuthenticationException.failed(AuthenticationPluginErrors.USER_NOT_FOUND);
        }
        if (user.isLocked()) {
            throw AuthenticationException.failed(AuthenticationPluginErrors.USER_IS_LOCKED);
        }
        if (!user.isEnabled()) {
            throw AuthenticationException.failed(AuthenticationPluginErrors.USER_IS_NOT_ENABLED);
        }
        if (user.isArchived()) {
            throw AuthenticationException.failed(AuthenticationPluginErrors.USER_IS_ARCHIVED);
        }

        PasswordCredential credential = passwordCredentialStore.findByUserId(user.getId()).orElse(null);
        if (credential == null || !credential.isEnabled()) {
            throw AuthenticationException.failed(AuthenticationPluginErrors.USER_CREDENTIAL_DISABLED);
        }
        if (request.getPassword() == null
                || !passwordEncoder.matches(request.getPassword(), credential.getPasswordHash())) {
            throw AuthenticationException.failed(AuthenticationPluginErrors.USER_ERROR_PASSWORD);
        }
        return AuthResult.success(user.getUsername(), user.getId(), user.getEmployeeNo(), user.getDisplayName());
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
