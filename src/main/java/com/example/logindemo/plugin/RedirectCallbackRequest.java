package com.example.logindemo.plugin;

import com.example.logindemo.model.EnterpriseAuth;

import java.util.Map;

/**
 * 跳转型认证插件收到的协议回调参数封装。
 *
 * @author kewen
 * @since 2026-12-05
 */
public class RedirectCallbackRequest {

    /** 当前认证源实例及其插件配置。 */
    private final EnterpriseAuth enterpriseAuth;

    /** 已知的认证轨迹 ID；协议回调可先为空，由插件通过 state 或 RelayState 解析。 */
    private final String traceId;

    /** 回调 query 或表单参数，OIDC 使用 code/state，SAML 使用 SAMLResponse/RelayState。 */
    private final Map<String, String> parameters;

    /** 当前请求携带的 Cookie，供插件执行协议相关的浏览器绑定校验。 */
    private final Map<String, String> cookies;

    public RedirectCallbackRequest(EnterpriseAuth enterpriseAuth, String traceId,
                                   Map<String, String> parameters, Map<String, String> cookies) {
        this.enterpriseAuth = enterpriseAuth;
        this.traceId = traceId;
        this.parameters = Map.copyOf(parameters);
        this.cookies = cookies == null ? Map.of() : Map.copyOf(cookies);
    }

    public EnterpriseAuth getEnterpriseAuth() {
        return enterpriseAuth;
    }

    public String getTraceId() {
        return traceId;
    }

    public Map<String, String> getParameters() {
        return parameters;
    }

    public Map<String, String> getCookies() {
        return cookies;
    }
}
