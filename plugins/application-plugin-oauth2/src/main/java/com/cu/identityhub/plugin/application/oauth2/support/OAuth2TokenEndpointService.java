package com.cu.identityhub.plugin.application.oauth2.support;

import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.Optional;
import tools.jackson.databind.ObjectMapper;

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

    /** JSON 处理器，用于读取已消费授权码协议数据中的已授予 scope。 */
    private final ObjectMapper objectMapper;

    public OAuth2TokenEndpointService(OAuth2ProtocolSupport protocolSupport,
                                      ApplicationRegistry applicationRegistry,
                                      OAuth2ApplicationConfigParser configParser,
                                      ObjectMapper objectMapper) {
        this.protocolSupport = protocolSupport;
        this.applicationRegistry = applicationRegistry;
        this.configParser = configParser;
        this.objectMapper = objectMapper;
    }

    /**
     * 执行 authorization_code 兑换。先认证客户端，再只读校验授权码绑定，
     * 全部通过后才原子消费；绑定校验失败不会消耗合法客户端尚未使用的授权码。
     *
     * @throws OAuth2EndpointException 授权类型、客户端凭据或授权码校验失败时抛出
     */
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
        // 常量时间比较：普通 equals 的短路会随首个不等字节位置泄露时序信息。
        String expectedSecret = config.getClientSecret();
        boolean secretMatches = expectedSecret != null && MessageDigest.isEqual(
                expectedSecret.getBytes(StandardCharsets.UTF_8), clientSecret.getBytes(StandardCharsets.UTF_8));
        if (!secretMatches) {
            throw new OAuth2EndpointException("invalid_client", "Invalid client_secret", 400);
        }

        // 4. 先只读加载授权码，完成插件、客户端与回调地址校验；校验失败不消费。
        String codeValue = parameters.get("code");
        if (codeValue == null || codeValue.isBlank()) {
            throw new OAuth2EndpointException("invalid_grant", "Authorization code is required", 400);
        }
        Optional<OAuth2AuthorizationCode> codeOpt =
                protocolSupport.findAuthorizationCode(codeValue, applicationPluginId);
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
        if (redirectUri == null || !redirectUri.equals(code.getRedirectUri())) {
            throw new OAuth2EndpointException("invalid_grant", "redirect_uri mismatch", 400);
        }

        // 6. 校验通过后再原子消费；并发兑换只有一个请求能成功。
        Optional<OAuth2AuthorizationCode> consumed =
                protocolSupport.consumeAuthorizationCode(codeValue, applicationPluginId);
        if (consumed.isEmpty()) {
            throw new OAuth2EndpointException("invalid_grant", "Invalid or expired authorization code", 400);
        }
        OAuth2AuthorizationCode consumedCode = consumed.get();

        // 7. 已授予 scope 只能来自授权码协议数据（授权时写入），解析失败/缺失
        //    回退配置默认清单；签发记录存此值，供 token 响应回带与声明过滤。
        String grantedScope = OAuth2ScopeSupport.scopeFromProtocolData(
                objectMapper, consumedCode.getProtocolData(), config.scopeString());

        // 8. 签发 access token，并保留授权码中的用户与客户端用于 userinfo。
        OAuth2AccessToken accessToken = protocolSupport.issueAccessToken(
                applicationPluginId, clientId, consumedCode.getUserId(), grantedScope);
        return new TokenExchangeResult(consumedCode, accessToken);
    }

    /** token 端点成功结果。 */
    public record TokenExchangeResult(OAuth2AuthorizationCode authorizationCode, OAuth2AccessToken accessToken) {
    }
}
