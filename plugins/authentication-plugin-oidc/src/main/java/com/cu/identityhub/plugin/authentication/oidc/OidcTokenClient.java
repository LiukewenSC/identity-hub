package com.cu.identityhub.plugin.authentication.oidc;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * OIDC 授权码交换客户端，使用 client_secret_basic 调用 IdP 令牌端点。
 *
 * @author kewen
 * @since 2026-12-05
 */
public class OidcTokenClient {

    /** 令牌交换失败诊断日志；只记录异常类型，不记录授权码、令牌或客户端密钥。 */
    private static final Logger log = LoggerFactory.getLogger(OidcTokenClient.class);

    /** 用于解析令牌端点的 Discovery 客户端。 */
    private final OidcDiscoveryClient discoveryClient;

    /** 用于调用令牌端点的 HTTP 客户端。 */
    private final RestClient restClient;

    public OidcTokenClient(OidcDiscoveryClient discoveryClient) {
        this(discoveryClient, OidcHttpClients.create());
    }

    OidcTokenClient(OidcDiscoveryClient discoveryClient, RestClient restClient) {
        this.discoveryClient = discoveryClient;
        this.restClient = restClient;
    }

    /**
     * 使用授权码、精确 redirect_uri 与 PKCE verifier 交换令牌，并拒绝错误响应。
     *
     * @throws AuthenticationException 令牌端点返回错误或响应缺少 id_token 时抛出
     */
    public OidcTokenResponse exchangeCode(OidcPluginConfig config, String code, String codeVerifier) {
        String tokenEndpoint = discoveryClient.getDocument(config).getTokenEndpoint();
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("code", code);
        form.add("redirect_uri", config.getRedirectUri());
        form.add("code_verifier", codeVerifier);

        try {
            OidcTokenResponse response = restClient.post()
                    .uri(tokenEndpoint)
                    .header(HttpHeaders.AUTHORIZATION, basicAuthorization(config))
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(OidcTokenResponse.class);
            if (response == null || response.getError() != null || response.getIdToken() == null) {
                throw AuthenticationException.channelFailure(AuthenticationPluginErrors.OIDC_TOKEN_EXCHANGE_FAILED);
            }
            return response;
        } catch (AuthenticationException e) {
            throw e;
        } catch (RuntimeException e) {
            log.warn("OIDC token exchange failed: exception={}", e.getClass().getSimpleName());
            throw AuthenticationException.channelFailure(AuthenticationPluginErrors.OIDC_TOKEN_EXCHANGE_FAILED);
        }
    }

    /** 生成 OAuth2 client_secret_basic 认证头；凭据按 RFC 6749 先做 form-urlencoded。 */
    private String basicAuthorization(OidcPluginConfig config) {
        String credentials = formEncode(config.getClientId()) + ":" + formEncode(config.getClientSecret());
        return "Basic " + Base64.getEncoder()
                .encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
    }

    /** 按 application/x-www-form-urlencoded 编码 Basic 凭据。 */
    private String formEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
