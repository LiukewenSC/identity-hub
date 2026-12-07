package com.cu.sso.application.core.model;

import java.util.List;

/**
 * 应用插件解析后的授权请求：宿主据此创建登录态，并在登录完成时把
 * 同一份回跳地址与授权参数交回插件。
 *
 * <p>parameters 必须保留插件解析阶段需要的全部协议材料，例如 OIDC 的
 * state、scope、nonce；宿主 MUST NOT 只挑选 state。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class ApplicationAuthorizeRequest {

    /** SP 的回跳地址。 */
    private final String redirectUri;

    /** 回跳 HTTP 方法，当前主要为 GET，预留给 POST 绑定的协议。 */
    private final String httpMethod;

    /** 授权参数列表。 */
    private final List<KeyValue> parameters;

    public ApplicationAuthorizeRequest(String redirectUri, String httpMethod, List<KeyValue> parameters) {
        this.redirectUri = redirectUri;
        this.httpMethod = httpMethod;
        this.parameters = parameters == null ? List.of() : List.copyOf(parameters);
    }

    /** 返回 SP 回跳地址。 */
    public String getRedirectUri() {
        return redirectUri;
    }

    /** 返回回跳 HTTP 方法。 */
    public String getHttpMethod() {
        return httpMethod;
    }

    /** 返回完整授权参数。 */
    public List<KeyValue> getParameters() {
        return parameters;
    }
}
