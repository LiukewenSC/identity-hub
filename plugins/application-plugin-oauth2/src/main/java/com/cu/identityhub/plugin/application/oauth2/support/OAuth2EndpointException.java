package com.cu.identityhub.plugin.application.oauth2.support;

/**
 * OAuth2/OIDC 端点错误：携带标准 error 与 HTTP 状态，供控制器直接映射。
 * 消息不得包含授权码、令牌、client_secret、state 或 nonce。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class OAuth2EndpointException extends RuntimeException {

    /** OAuth2 标准 error 取值。 */
    private final String error;

    /** HTTP 状态码。 */
    private final int status;

    public OAuth2EndpointException(String error, String description, int status) {
        super(description);
        this.error = error;
        this.status = status;
    }

    /** 返回 OAuth2 标准 error 取值。 */
    public String getError() {
        return error;
    }

    /** 返回对外 HTTP 状态码。 */
    public int getStatus() {
        return status;
    }
}
