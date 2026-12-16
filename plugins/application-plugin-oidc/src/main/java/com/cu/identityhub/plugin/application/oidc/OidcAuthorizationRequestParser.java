package com.cu.identityhub.plugin.application.oidc;

import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.application.core.model.KeyValue;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ScopeSupport;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * OIDC 授权请求解析：校验 response_type、openid scope、nonce 与登记回调地址。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class OidcAuthorizationRequestParser {

    /** OIDC 应用配置解析器。 */
    private final OidcApplicationConfigParser configParser;

    public OidcAuthorizationRequestParser(OidcApplicationConfigParser configParser) {
        this.configParser = configParser;
    }

    /**
     * 校验并返回宿主可持久化的授权上下文。
     *
     * @throws ApplicationPluginException 响应类型、client_id 或回跳地址不合法时抛出
     */
    public ParsedAuthorizationRequest parse(ApplicationPluginInstanceView application, Map<String, String> parameters) {
        OidcApplicationConfig config = configParser.parse(application);

        String responseType = parameters.get("response_type");
        if (!"code".equals(responseType)) {
            throw new ApplicationPluginException(
                    ApplicationPluginErrorCode.UNSUPPORTED_RESPONSE_TYPE,
                    "unsupported_response_type",
                    "Only response_type=code is supported");
        }

        String clientId = parameters.get("client_id");
        if (clientId == null || !clientId.equals(application.applicationPluginInstanceKey())) {
            throw new ApplicationPluginException(
                    ApplicationPluginErrorCode.INVALID_AUTHORIZATION_REQUEST,
                    "invalid_request",
                    "Invalid client_id");
        }

        String redirectUri = parameters.get("redirect_uri");
        if (redirectUri == null || redirectUri.isBlank()) {
            throw new ApplicationPluginException(
                    ApplicationPluginErrorCode.INVALID_REDIRECT_URI,
                    "invalid_request",
                    "redirect_uri is required");
        }
        if (!config.isRedirectUriRegistered(redirectUri)) {
            throw new ApplicationPluginException(
                    ApplicationPluginErrorCode.INVALID_REDIRECT_URI,
                    "invalid_request",
                    "redirect_uri is not registered");
        }

        String scope = parameters.get("scope");
        if (!OidcApplicationConfig.containsOpenId(scope)) {
            throw new ApplicationPluginException(
                    ApplicationPluginErrorCode.INVALID_AUTHORIZATION_REQUEST,
                    "invalid_scope",
                    "openid scope is required");
        }
        // openid 必含之上再做子集校验：含未登记取值同样以 invalid_scope 拒绝，
        // 不得建登录态；openid 本身不在登记清单时也会在此被拒。
        OAuth2ScopeSupport.resolveGrantedScope(scope, config.getScopes());

        String nonce = parameters.get("nonce");
        if (nonce == null || nonce.isBlank()) {
            throw new ApplicationPluginException(
                    ApplicationPluginErrorCode.INVALID_AUTHORIZATION_REQUEST,
                    "invalid_request",
                    "nonce is required");
        }

        return new ParsedAuthorizationRequest(redirectUri, "GET", toKeyValues(parameters));
    }

    /** 把请求参数 Map 转为保持顺序的键值列表，确保 nonce/scope 不丢失。 */
    private List<KeyValue> toKeyValues(Map<String, String> parameters) {
        List<KeyValue> values = new ArrayList<>();
        parameters.forEach((key, value) -> values.add(new KeyValue(key, value)));
        return values;
    }
}
