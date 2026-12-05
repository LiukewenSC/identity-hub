package com.example.logindemo.plugin;

import java.util.Map;

/**
 * 跳转型认证插件收到的协议回调参数封装。
 *
 * @author kewen
 * @since 2026-12-05
 */
public class RedirectCallbackRequest {

    /** 回调路径中的认证源业务标识。 */
    private final String enterpriseAuthId;

    /** 已知的认证轨迹 ID；协议回调可先为空，由插件通过 state 或 RelayState 解析。 */
    private final String traceId;

    /** 回调 query 或表单参数，OIDC 使用 code/state，SAML 使用 SAMLResponse/RelayState。 */
    private final Map<String, String> parameters;

    public RedirectCallbackRequest(String enterpriseAuthId, String traceId, Map<String, String> parameters) {
        this.enterpriseAuthId = enterpriseAuthId;
        this.traceId = traceId;
        this.parameters = Map.copyOf(parameters);
    }

    public String getEnterpriseAuthId() {
        return enterpriseAuthId;
    }

    public String getTraceId() {
        return traceId;
    }

    public Map<String, String> getParameters() {
        return parameters;
    }
}
