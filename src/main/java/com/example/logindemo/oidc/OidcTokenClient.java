package com.example.logindemo.oidc;

import com.example.logindemo.config.AppProperties;
import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * OIDC 授权码交换客户端，使用 client_secret_basic 调用 IdP 令牌端点。
 *
 * @author kewen
 * @since 2026-12-05
 */
@Service
public class OidcTokenClient {

    /** 本地 OIDC 客户端配置。 */
    private final AppProperties.Oidc properties;

    /** 用于解析令牌端点的 Discovery 客户端。 */
    private final OidcDiscoveryClient discoveryClient;

    /** 用于调用令牌端点的 HTTP 客户端。 */
    private final RestClient restClient;

    @Autowired
    public OidcTokenClient(AppProperties appProperties, OidcDiscoveryClient discoveryClient) {
        this(appProperties.getOidc(), discoveryClient, RestClient.create());
    }

    OidcTokenClient(AppProperties.Oidc properties,
                    OidcDiscoveryClient discoveryClient,
                    RestClient restClient) {
        this.properties = properties;
        this.discoveryClient = discoveryClient;
        this.restClient = restClient;
    }

    /** 使用授权码、精确 redirect_uri 与 PKCE verifier 交换令牌，并拒绝错误响应。 */
    public OidcTokenResponse exchangeCode(String code, String codeVerifier) {
        String tokenEndpoint = discoveryClient.getDocument().getTokenEndpoint();
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("code", code);
        form.add("redirect_uri", properties.getRedirectUri());
        form.add("code_verifier", codeVerifier);

        try {
            OidcTokenResponse response = restClient.post()
                    .uri(tokenEndpoint)
                    .header(HttpHeaders.AUTHORIZATION, basicAuthorization())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(OidcTokenResponse.class);
            if (response == null || response.getError() != null || response.getIdToken() == null) {
                throw new BusinessException(ErrorCode.OIDC_TOKEN_EXCHANGE_FAILED);
            }
            return response;
        } catch (BusinessException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new BusinessException(ErrorCode.OIDC_TOKEN_EXCHANGE_FAILED);
        }
    }

    /** 生成 OAuth2 client_secret_basic 认证头。 */
    private String basicAuthorization() {
        String credentials = properties.getClientId() + ":" + properties.getClientSecret();
        return "Basic " + java.util.Base64.getEncoder()
                .encodeToString(credentials.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
