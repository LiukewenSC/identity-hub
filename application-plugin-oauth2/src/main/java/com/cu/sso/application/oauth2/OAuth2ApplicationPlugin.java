package com.cu.sso.application.oauth2;

import com.cu.sso.application.core.ApplicationPlugin;
import com.cu.sso.application.core.model.ApplicationAuthorizeRequest;
import com.cu.sso.application.core.model.ApplicationInstanceView;
import com.cu.sso.application.core.model.ApplicationPluginErrorCode;
import com.cu.sso.application.core.model.ApplicationPluginException;
import com.cu.sso.application.core.model.ApplicationSessionView;
import com.cu.sso.application.core.model.CrossSiteRedirectDirective;
import com.cu.sso.application.core.model.KeyValue;
import com.cu.sso.application.oauth2.support.OAuth2ApplicationConfig;
import com.cu.sso.application.oauth2.support.OAuth2ApplicationConfigParser;
import com.cu.sso.application.oauth2.support.OAuth2ProtocolSupport;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * OAuth2 应用插件：校验授权参数、签发一次性授权码并生成 GET 回跳指令。
 * 兼容静态 SP 原有的 /oauth/authorize → /oauth/token → /oidc/userinfo 闭环。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class OAuth2ApplicationPlugin implements ApplicationPlugin {

    /** 插件标识。 */
    public static final String PLUGIN_ID = "oauth2";

    /** 授权码/token 共享支持。 */
    private final OAuth2ProtocolSupport protocolSupport;

    /** 应用配置解析器。 */
    private final OAuth2ApplicationConfigParser configParser;

    /** JSON 处理器，用于构造插件私有协议数据。 */
    private final ObjectMapper objectMapper;

    public OAuth2ApplicationPlugin(OAuth2ProtocolSupport protocolSupport,
                                   OAuth2ApplicationConfigParser configParser,
                                   ObjectMapper objectMapper) {
        this.protocolSupport = protocolSupport;
        this.configParser = configParser;
        this.objectMapper = objectMapper;
    }

    @Override
    public String applicationPluginId() {
        return PLUGIN_ID;
    }

    @Override
    public String displayName() {
        return "OAuth2";
    }

    @Override
    public ApplicationAuthorizeRequest parseAuthorizationRequest(
            ApplicationInstanceView application, Map<String, String> parameters) {
        OAuth2ApplicationConfig config = configParser.parse(application);

        String responseType = parameters.get("response_type");
        if (!"code".equals(responseType)) {
            throw new ApplicationPluginException(
                    ApplicationPluginErrorCode.UNSUPPORTED_RESPONSE_TYPE,
                    "unsupported_response_type",
                    "Only response_type=code is supported");
        }

        String clientId = parameters.get("client_id");
        if (clientId == null || !clientId.equals(application.getApplicationKey())) {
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

        return new ApplicationAuthorizeRequest(redirectUri, "GET", toKeyValues(parameters));
    }

    @Override
    public CrossSiteRedirectDirective finishAuthorization(ApplicationSessionView session) {
        ApplicationInstanceView application = session.getApplication();
        OAuth2ApplicationConfig config = configParser.parse(application);

        String redirectUri = hasText(session.getRedirectUri()) ? session.getRedirectUri() : "/sp/callback";
        String state = session.parameter("state");
        String scope = hasText(session.parameter("scope")) ? session.parameter("scope") : config.scopeString();

        String code = protocolSupport.issueAuthorizationCode(
                PLUGIN_ID,
                application.getApplicationKey(),
                session.getUdAccountUuid(),
                redirectUri,
                state,
                session.getBindSessionId(),
                protocolData(scope));

        CrossSiteRedirectDirective csrd = new CrossSiteRedirectDirective();
        csrd.setAction(redirectUri);
        csrd.setMethod("GET");
        List<KeyValue> params = new ArrayList<>();
        params.add(new KeyValue("code", code));
        if (state != null) {
            params.add(new KeyValue("state", state));
        }
        csrd.setParameters(params);
        csrd.setPostParameters(List.of());
        return csrd;
    }

    private List<KeyValue> toKeyValues(Map<String, String> parameters) {
        List<KeyValue> values = new ArrayList<>();
        parameters.forEach((key, value) -> values.add(new KeyValue(key, value)));
        return values;
    }

    private String protocolData(String scope) {
        try {
            return objectMapper.writeValueAsString(Map.of("scope", scope == null ? "" : scope));
        } catch (JacksonException e) {
            throw new IllegalStateException("Failed to serialize OAuth2 protocol data", e);
        }
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
