package com.cu.identityhub.plugin.application.core.model;

import java.util.List;

/**
 * 应用插件解析后的授权请求材料：由插件在解析阶段产出（插件→宿主方向），
 * 宿主据此创建登录态，并在登录完成时把同一份回跳地址与授权参数交回插件。
 *
 * <p>parameters 必须保留插件解析阶段需要的全部协议材料，例如 OIDC 的
 * state、scope、nonce；宿主 MUST NOT 只挑选 state。</p>
 *
 * @param redirectUri SP 的回跳地址
 * @param httpMethod  回跳 HTTP 方法，当前主要为 GET，预留给 POST 绑定的协议
 * @param parameters  授权参数列表
 * @author kewen
 * @since 2026-12-07
 */
public record ParsedAuthorizationRequest(String redirectUri, String httpMethod, List<KeyValue> parameters) {

    public ParsedAuthorizationRequest {
        parameters = parameters == null ? List.of() : List.copyOf(parameters);
    }
}
