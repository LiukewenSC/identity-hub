package com.cu.sso.server.authentication.api.dto;

/**
 * 统一凭据提交请求体：一次认证轨迹只提交一种凭据，
 * 由宿主根据当前插件类型校验 credential 的形状。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class AuthenticateRequest {

    /** 本次认证轨迹 ID。 */
    private String traceId;

    /** 带类型的认证凭据。 */
    private Credential credential;

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }

    public Credential getCredential() {
        return credential;
    }

    public void setCredential(Credential credential) {
        this.credential = credential;
    }
}
