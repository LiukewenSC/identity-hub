package com.cu.identityhub.plugin.authentication.core.model;

import java.util.Map;

/**
 * 跳转型认证插件回调阶段的协议材料包装。
 * 认证轨迹的识别在两阶段中由宿主完成：resolveTraceId 阶段插件只读取材料定位轨迹，
 * {@link AuthTraceView} 出现在 evaluateCallback 阶段。
 *
 * @param authenticationPluginInstanceView 当前认证实例视图
 * @param parameters                       回调 query 与表单参数（OIDC 使用 code/state，SAML 使用 SAMLResponse/RelayState）
 * @param cookies                          当前浏览器携带的 Cookie（协议回调上下文，不可变）
 * @author kewen
 * @since 2026-12-05
 */
public record RedirectCallbackRequest(
        AuthenticationPluginInstanceView authenticationPluginInstanceView,
        Map<String, String> parameters,
        Map<String, String> cookies) {

    public RedirectCallbackRequest {
        parameters = Map.copyOf(parameters);
        cookies = cookies == null ? Map.of() : Map.copyOf(cookies);
    }
}
