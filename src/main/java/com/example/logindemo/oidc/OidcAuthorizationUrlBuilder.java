package com.example.logindemo.oidc;

import com.example.logindemo.model.OidcAuthContext;
import com.example.logindemo.service.impl.OidcProtocolContextService;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * OIDC 授权 URL 构造器，统一生成授权码模式所需的完整参数。
 *
 * @author kewen
 * @since 2026-12-05
 */
@Service
public class OidcAuthorizationUrlBuilder {

    /** 用于读取授权端点的 Discovery 客户端。 */
    private final OidcDiscoveryClient discoveryClient;

    /** 用于计算 PKCE S256 challenge 的协议上下文服务。 */
    private final OidcProtocolContextService protocolContextService;

    public OidcAuthorizationUrlBuilder(OidcDiscoveryClient discoveryClient,
                                       OidcProtocolContextService protocolContextService) {
        this.discoveryClient = discoveryClient;
        this.protocolContextService = protocolContextService;
    }

    /** 构造包含 code、state、nonce、scope 与 PKCE S256 的外部授权地址。 */
    public String build(OidcPluginConfig config, OidcAuthContext context) {
        String authorizationEndpoint = discoveryClient.getDocument(config).getAuthorizationEndpoint();
        return UriComponentsBuilder.fromUriString(authorizationEndpoint)
                .queryParam("response_type", "code")
                .queryParam("client_id", config.getClientId())
                .queryParam("redirect_uri", config.getRedirectUri())
                .queryParam("scope", String.join(" ", config.getScopes()))
                .queryParam("state", context.getState())
                .queryParam("nonce", context.getNonce())
                .queryParam("code_challenge", protocolContextService.codeChallenge(context.getCodeVerifier()))
                .queryParam("code_challenge_method", "S256")
                .build()
                .encode()
                .toUriString();
    }
}
