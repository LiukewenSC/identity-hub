package com.cu.sso.application.oauth2.support;

import com.cu.sso.application.core.host.ApplicationRegistry;
import com.cu.sso.application.core.model.ApplicationPluginInstanceView;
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
     *
     * @throws OAuth2EndpointException 授权类型、客户端凭据或授权码校验失败时抛出
     */
    @Transactional
    public TokenExchangeResult exchange(String applicationPluginId,
                                        Map<String, String> parameters,
                                        String authorizationHeader) {
        // 1. 只接受授权码模式。
        String grantType = parameters.get("grant_type");
        if (!"authorization_code".equals(grantType)) {
            throw new OAuth2EndpointException("unsupported_grant_type", "Only authorization_code is supported", 400);
        }

        // 2. 客户端凭据支持表单与 HTTP Basic 两种形式。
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

        // 3. 先认证客户端，避免未授权请求消耗合法用户尚未使用的授权码。
        ApplicationPluginInstanceView application = applicationRegistry
                .findByApplicationPluginIdAndKey(applicationPluginId, clientId)
                .orElseThrow(() -> new OAuth2EndpointException("invalid_client", "Unknown client_id", 400));
        OAuth2ApplicationConfig config = configParser.parse(application);
        if (!config.getClientSecret().equals(clientSecret)) {
            throw new OAuth2EndpointException("invalid_client", "Invalid client_secret", 400);
        }

        // 4. 消费一次性授权码；事务由本方法所在服务边界覆盖。
        String codeValue = parameters.get("code");
        if (codeValue == null || codeValue.isBlank()) {
            throw new OAuth2EndpointException("invalid_grant", "Authorization code is required", 400);
        }
        Optional<OAuth2AuthorizationCode> codeOpt = protocolSupport.consumeAuthorizationCode(codeValue);
        if (codeOpt.isEmpty()) {
            throw new OAuth2EndpointException("invalid_grant", "Invalid or expired authorization code", 400);
        }

        // 5. 校验授权码与当前插件、客户端、回跳地址的绑定关系。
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

        // 6. 签发 access token，并保留授权码中的用户与客户端用于 userinfo。
        OAuth2AccessToken accessToken = protocolSupport.issueAccessToken(
                applicationPluginId, clientId, code.getUdAccountUuid(), null);
        return new TokenExchangeResult(code, accessToken);
    }

    /** token 端点成功结果。 */
    public record TokenExchangeResult(OAuth2AuthorizationCode authorizationCode, OAuth2AccessToken accessToken) {
    }
}
