package com.cu.identityhub.plugin.authentication.core;

import com.cu.identityhub.plugin.authentication.core.model.AuthResult;
import com.cu.identityhub.plugin.authentication.core.model.AuthTraceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthType;
import com.cu.identityhub.plugin.authentication.core.model.RedirectCallbackRequest;

import java.util.Optional;

/**
 * 跳转型认证插件 SPI：OIDC、SAML 等外部 IdP 认证统一实现该接口。
 * 回调分两阶段执行，宿主据此把认证轨迹的核验留在自己一侧。
 *
 * @author kewen
 * @since 2026-12-05
 */
public interface RedirectAuthenticationPlugin extends AuthenticationPlugin {

    /** 协议回调使用的浏览器绑定 Cookie 名；无协议 Cookie 时返回 null。 */
    default String callbackCookieName() {
        return null;
    }

    @Override
    default AuthType authType() {
        return AuthType.REDIRECT;
    }

    /**
     * 第一阶段：从回调材料定位本次认证轨迹的 traceId。
     * 该方法 MUST 只读，不得消费协议上下文或推进登录流程；
     * 无法关联轨迹时返回空 Optional，由宿主按轨迹失效处理。
     */
    Optional<String> resolveTraceId(RedirectCallbackRequest request);

    /**
     * 第二阶段：完成协议校验并返回认证身份。
     * 宿主已核验轨迹归属与状态，插件不得写认证轨迹。
     */
    AuthResult evaluateCallback(RedirectCallbackRequest request, AuthTraceView trace);
}
