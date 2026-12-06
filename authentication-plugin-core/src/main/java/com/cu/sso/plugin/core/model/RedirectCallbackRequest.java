package com.cu.sso.plugin.core.model;

import java.util.Map;

/**
 * 跳转型认证插件收到的协议回调参数封装。
 * 认证轨迹标识不在这里：它由插件先在 resolveTraceId 阶段解析、再由宿主核验后
 * 以 AuthTraceView 传入 evaluateCallback。
 *
 * @author kewen
 * @since 2026-12-05
 */
public class RedirectCallbackRequest {

    /** 当前认证插件实例及其插件配置。 */
    private final AuthenticationPluginInstanceView authenticationPluginInstanceView;

    /** 回调 query 或表单参数，OIDC 使用 code/state，SAML 使用 SAMLResponse/RelayState。 */
    private final Map<String, String> parameters;

    /** 当前请求携带的 Cookie，供插件执行协议相关的浏览器绑定校验。 */
    private final Map<String, String> cookies;

    public RedirectCallbackRequest(AuthenticationPluginInstanceView authenticationPluginInstanceView,
                                   Map<String, String> parameters,
                                   Map<String, String> cookies) {
        this.authenticationPluginInstanceView = authenticationPluginInstanceView;
        this.parameters = Map.copyOf(parameters);
        this.cookies = cookies == null ? Map.of() : Map.copyOf(cookies);
    }

    public AuthenticationPluginInstanceView getAuthenticationPluginInstanceView() {
        return authenticationPluginInstanceView;
    }

    public Map<String, String> getParameters() {
        return parameters;
    }

    public Map<String, String> getCookies() {
        return cookies;
    }
}
