package com.cu.identityhub.plugin.authentication.oidc;

import java.util.List;

/**
 * OIDC Discovery 文档中登录客户端所需的配置投影。
 *
 * @author kewen
 * @since 2026-12-05
 */
public class OidcDiscoveryDocument {

    /** IdP issuer，必须与本地配置及 ID Token 的 iss 完全一致。 */
    private String issuer;

    /** 授权端点地址。 */
    private String authorizationEndpoint;

    /** 令牌端点地址。 */
    private String tokenEndpoint;

    /** JWKS 公钥集地址。 */
    private String jwksUri;

    /** IdP 声明的响应类型集合。 */
    private List<String> responseTypesSupported;

    /** IdP 声明的 ID Token 签名算法集合。 */
    private List<String> idTokenSigningAlgValuesSupported;

    public String getIssuer() {
        return issuer;
    }

    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }

    public String getAuthorizationEndpoint() {
        return authorizationEndpoint;
    }

    public void setAuthorizationEndpoint(String authorizationEndpoint) {
        this.authorizationEndpoint = authorizationEndpoint;
    }

    public String getTokenEndpoint() {
        return tokenEndpoint;
    }

    public void setTokenEndpoint(String tokenEndpoint) {
        this.tokenEndpoint = tokenEndpoint;
    }

    public String getJwksUri() {
        return jwksUri;
    }

    public void setJwksUri(String jwksUri) {
        this.jwksUri = jwksUri;
    }

    public List<String> getResponseTypesSupported() {
        return responseTypesSupported;
    }

    public void setResponseTypesSupported(List<String> responseTypesSupported) {
        this.responseTypesSupported = responseTypesSupported;
    }

    public List<String> getIdTokenSigningAlgValuesSupported() {
        return idTokenSigningAlgValuesSupported;
    }

    public void setIdTokenSigningAlgValuesSupported(List<String> idTokenSigningAlgValuesSupported) {
        this.idTokenSigningAlgValuesSupported = idTokenSigningAlgValuesSupported;
    }
}
