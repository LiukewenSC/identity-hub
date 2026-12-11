package com.cu.identityhub.plugin.authentication.oidc;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * OIDC 令牌端点响应，保留登录流程需要的 access token 与 ID Token。
 *
 * @author kewen
 * @since 2026-12-05
 */
public class OidcTokenResponse {

    /** IdP 签发的不透明访问令牌。 */
    @JsonProperty("access_token")
    private String accessToken;

    /** 访问令牌类型，通常为 Bearer。 */
    @JsonProperty("token_type")
    private String tokenType;

    /** IdP 签发的 ID Token，登录客户端必须完成签名与声明校验。 */
    @JsonProperty("id_token")
    private String idToken;

    /** 访问令牌有效期，单位秒。 */
    @JsonProperty("expires_in")
    private Long expiresIn;

    /** OAuth2 错误码，正常响应时为 null。 */
    private String error;

    /** OAuth2 错误描述，仅用于服务端判断，不直接返回浏览器。 */
    @JsonProperty("error_description")
    private String errorDescription;

    public String getAccessToken() {
        return accessToken;
    }

    public void setAccessToken(String accessToken) {
        this.accessToken = accessToken;
    }

    public String getTokenType() {
        return tokenType;
    }

    public void setTokenType(String tokenType) {
        this.tokenType = tokenType;
    }

    public String getIdToken() {
        return idToken;
    }

    public void setIdToken(String idToken) {
        this.idToken = idToken;
    }

    public Long getExpiresIn() {
        return expiresIn;
    }

    public void setExpiresIn(Long expiresIn) {
        this.expiresIn = expiresIn;
    }

    public String getError() {
        return error;
    }

    public void setError(String error) {
        this.error = error;
    }

    public String getErrorDescription() {
        return errorDescription;
    }

    public void setErrorDescription(String errorDescription) {
        this.errorDescription = errorDescription;
    }
}
