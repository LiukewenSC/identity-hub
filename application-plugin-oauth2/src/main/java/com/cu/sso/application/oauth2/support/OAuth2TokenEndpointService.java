package com.cu.sso.application.oauth2.support;

import com.cu.sso.application.core.host.ApplicationRegistry;
import com.cu.sso.application.core.model.ApplicationInstanceView;
import java.util.Map;
import java.util.Optional;
import org.springframework.transaction.annotation.Transactional;

/**
 * OAuth2 token 端点共享逻辑：客户端认证、授权码消费、access token 签发。
 * OIDC 插件复用该服务后再追加 id_token 签发。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class OAuth2TokenEndpointService {

    /** 授权码/token 私有状态支持。 */
    private final OAuth2ProtocolSupport protocolSupport;

    /** 通用应用注册表。 */
    private final ApplicationRegistry applicationRegistry;

    /** 应用配置解析器。 */
    private final OAuth2ApplicationConfigParser configParser;

    public OAuth2TokenEndpointService(OAuth2ProtocolSupport protocolSupport,
                                      ApplicationRegistry applicationRegistry,
                                      OAuth2ApplicationConfigParser configParser) {
        this.protocolSupport = protocolSupport;
        this.applicationRegistry = applicationRegistry;
        this.configParser = configParser;
    }

    /**
     * 执行 authorization_code 兑换。先认证客户端，再消费授权码，
     * 失败时不消耗合法客户端尚未使用的授权码。
     */
    @Transactional
    public TokenExchangeResult exchange(String applicationPluginId,
                                        Map<String, String> parameters,
                                        String authorizationHeader) {
        String grantType = parameters.get("grant_type");
        if (!"authorization_code".equals(grantType)) {
            throw new OAuth2EndpointException("unsupported_grant_type", "Only authorization_code is supported", 400);
        }

        String clientId = parameters.get("client_id");
        String clientSecret = parameters.get("client_secret");
        String[] basic = OAuth2RequestParameters.basicCredentials(authorizationHeader);
        if (basic != null) {
            if (clientId == null) {
                clientId = basic[0];
            }
            if (clientSecret == null) {
                clientSecret = basic[1];
            }
        }
        if (clientId == null || clientSecret == null) {
            throw new OAuth2EndpointException("invalid_client", "client_id and client_secret are required", 400);
        }

        ApplicationInstanceView application = applicationRegistry
                .findByPluginIdAndKey(applicationPluginId, clientId)
                .orElseThrow(() -> new OAuth2EndpointException("invalid_client", "Unknown client_id", 400));
        OAuth2ApplicationConfig config = configParser.parse(application);
        if (!config.getClientSecret().equals(clientSecret)) {
            throw new OAuth2EndpointException("invalid_client", "Invalid client_secret", 400);
        }

        String codeValue = parameters.get("code");
        if (codeValue == null || codeValue.isBlank()) {
            throw new OAuth2EndpointException("invalid_grant", "Authorization code is required", 400);
        }
        Optional<OAuth2AuthorizationCode> codeOpt = protocolSupport.consumeAuthorizationCode(codeValue);
        if (codeOpt.isEmpty()) {
            throw new OAuth2EndpointException("invalid_grant", "Invalid or expired authorization code", 400);
        }

        OAuth2AuthorizationCode code = codeOpt.get();
        if (!applicationPluginId.equals(code.getApplicationPluginId())) {
            throw new OAuth2EndpointException("invalid_grant", "Code was issued by a different application plugin", 400);
        }
        if (!clientId.equals(code.getClientId())) {
            throw new OAuth2EndpointException("invalid_grant", "Code was issued to a different client", 400);
        }
        String redirectUri = parameters.get("redirect_uri");
        if (redirectUri != null && !redirectUri.equals(code.getRedirectUri())) {
            throw new OAuth2EndpointException("invalid_grant", "redirect_uri mismatch", 400);
        }

        OAuth2AccessToken accessToken = protocolSupport.issueAccessToken(
                applicationPluginId, clientId, code.getUdAccountUuid(), null);
        return new TokenExchangeResult(code, accessToken);
    }

    /** token 端点成功结果。 */
    public record TokenExchangeResult(OAuth2AuthorizationCode authorizationCode, OAuth2AccessToken accessToken) {
    }
}
