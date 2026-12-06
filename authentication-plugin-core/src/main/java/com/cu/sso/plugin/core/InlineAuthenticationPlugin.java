package com.cu.sso.plugin.core;

import com.cu.sso.plugin.core.model.AuthRequest;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.AuthTraceView;
import com.cu.sso.plugin.core.model.AuthType;

/**
 * 内联认证插件扩展 SPI：插件在后端直接校验凭据，
 * 而不是跳转到外部认证源完成认证。
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface InlineAuthenticationPlugin extends AuthenticationPlugin {

    @Override
    default AuthType authType() {
        return AuthType.INLINE;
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
