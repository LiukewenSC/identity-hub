package com.cu.identityhub.plugin.authentication.core;

import com.cu.identityhub.plugin.authentication.core.model.AuthCredential;
import com.cu.identityhub.plugin.authentication.core.model.AuthCredentialRequest;
import com.cu.identityhub.plugin.authentication.core.model.AuthRequest;
import com.cu.identityhub.plugin.authentication.core.model.AuthResult;
import com.cu.identityhub.plugin.authentication.core.model.AuthTraceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthType;

/**
 * 内联认证插件扩展 SPI：插件在后端直接校验凭据，
 * 而不是跳转到外部认证源完成认证。
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface InlineAuthenticationPlugin extends CredentialAuthenticationPlugin {

    @Override
    default AuthType authType() {
        return AuthType.INLINE;
    }

    /**
     * 把渠道无关的密码凭据转换为 {@link AuthRequest} 并交给现有密码校验逻辑。
     *
     * @param request 统一凭据请求
     * @param trace   宿主已核验通过的认证轨迹只读视图
     * @return 认证结果
     */
    @Override
    default AuthResult authenticate(AuthCredentialRequest request, AuthTraceView trace) {
        CredentialAuthenticationPlugin.requireType(request, AuthCredential.TYPE_PASSWORD);
        String username = CredentialAuthenticationPlugin.requiredValue(request, "username");
        String password = CredentialAuthenticationPlugin.requiredValue(request, "password");
        return authenticate(new AuthRequest(
                request.traceId(),
                request.authenticationPluginInstanceView(),
                username,
                password), trace);
    }

    /**
     * 用请求携带的凭据认证用户。插件只负责判定凭据是否有效并返回身份，
     * 认证轨迹的核验与回填由宿主完成。
     *
     * @param request 包含凭据等认证输入
     * @param trace   宿主已核验通过的认证轨迹只读视图
     * @return 认证结果
     */
    AuthResult authenticate(AuthRequest request, AuthTraceView trace);
}
