package com.cu.sso.application.oidc;

import com.cu.sso.application.core.ApplicationPlugin;
import com.cu.sso.application.core.model.ApplicationAuthorizeRequest;
import com.cu.sso.application.core.model.ApplicationInstanceView;
import com.cu.sso.application.core.model.ApplicationPluginErrorCode;
import com.cu.sso.application.core.model.ApplicationPluginException;
import com.cu.sso.application.core.model.ApplicationSessionView;
import com.cu.sso.application.core.model.CrossSiteRedirectDirective;
import com.cu.sso.application.core.model.KeyValue;
import com.cu.sso.application.oauth2.support.OAuth2ProtocolSupport;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * OIDC 应用插件：校验 OIDC 授权请求，签发绑定 nonce/scope 的一次性授权码，
 * 并在登录完成时生成 GET 回跳指令。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class OidcApplicationPlugin implements ApplicationPlugin {

    /** 插件标识。 */
    public static final String PLUGIN_ID = "oidc";

    /** 授权码/token 共享支持。 */
    private final OAuth2ProtocolSupport protocolSupport;

    /** OIDC 授权请求解析器。 */
    private final OidcAuthorizationRequestParser authorizationRequestParser;

    /** OIDC 应用配置解析器。 */
    private final OidcApplicationConfigParser configParser;

    /** JSON 处理器，用于写入 nonce/scope 协议数据。 */
    private final ObjectMapper objectMapper;

    public OidcApplicationPlugin(OAuth2ProtocolSupport protocolSupport,
                                 OidcAuthorizationRequestParser authorizationRequestParser,
                                 OidcApplicationConfigParser configParser,
                                 ObjectMapper objectMapper) {
        this.protocolSupport = protocolSupport;
        this.authorizationRequestParser = authorizationRequestParser;
        this.configParser = configParser;
        this.objectMapper = objectMapper;
    }

    @Override
    public String applicationPluginId() {
        return PLUGIN_ID;
    }

    @Override
    public String displayName() {
        return "OIDC";
    }

    @Override
    public ApplicationAuthorizeRequest parseAuthorizationRequest(
            ApplicationInstanceView application, Map<String, String> parameters) {
        return authorizationRequestParser.parse(application, parameters);
    }

    @Override
    public CrossSiteRedirectDirective finishAuthorization(ApplicationSessionView session) {
        ApplicationInstanceView application = session.getApplication();
        OidcApplicationConfig config = configParser.parse(application);

        String redirectUri = session.getRedirectUri();
        if (redirectUri == null || redirectUri.isBlank()) {
            throw new ApplicationPluginException(
                    ApplicationPluginErrorCode.INVALID_PROTOCOL_STATE,
                    "invalid_request",
                    "OIDC redirect_uri is missing");
        }

        String nonce = session.parameter("nonce");
        if (nonce == null || nonce.isBlank()) {
            throw new ApplicationPluginException(
                    ApplicationPluginErrorCode.INVALID_PROTOCOL_STATE,
                    "invalid_request",
                    "OIDC nonce is missing");
        }

        String state = session.parameter("state");
        String scope = session.parameter("scope");
        if (scope == null || scope.isBlank()) {
            scope = String.join(" ", config.getScopes());
        }

        String code = protocolSupport.issueAuthorizationCode(
                PLUGIN_ID,
                application.getApplicationKey(),
                session.getUdAccountUuid(),
                redirectUri,
                state,
                session.getBindSessionId(),
                protocolData(nonce, scope));

        CrossSiteRedirectDirective csrd = new CrossSiteRedirectDirective();
        csrd.setAction(redirectUri);
        csrd.setMethod("GET");
        List<KeyValue> parameters = new ArrayList<>();
        parameters.add(new KeyValue("code", code));
        if (state != null) {
            parameters.add(new KeyValue("state", state));
        }
        csrd.setParameters(parameters);
        csrd.setPostParameters(List.of());
        return csrd;
    }

    private String protocolData(String nonce, String scope) {
        try {
            return objectMapper.writeValueAsString(Map.of(
                    "nonce", nonce,
                    "scope", scope == null ? "" : scope));
        } catch (JacksonException e) {
            throw new IllegalStateException("Failed to serialize OIDC protocol data", e);
        }
    }
}
