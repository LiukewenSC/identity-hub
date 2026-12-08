package com.cu.sso.plugin.core.model;

/**
 * 统一凭据认证请求：轨迹 ID、当前实例视图与渠道无关凭据。
 * 插件通过该对象解释凭据类型和字段，宿主不参与具体凭据语义。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class AuthCredentialRequest {

    /** 本次认证轨迹 ID。 */
    private final String traceId;

    /** 当前认证插件实例及其插件配置。 */
    private final AuthenticationPluginInstanceView authenticationPluginInstanceView;

    /** 渠道无关的认证凭据；可能为 null，由插件拒绝。 */
    private final AuthCredential credential;

    public AuthCredentialRequest(String traceId,
                                 AuthenticationPluginInstanceView authenticationPluginInstanceView,
                                 AuthCredential credential) {
        this.traceId = traceId;
        this.authenticationPluginInstanceView = authenticationPluginInstanceView;
        this.credential = credential;
    }

    public String getTraceId() {
        return traceId;
    }

    public AuthenticationPluginInstanceView getAuthenticationPluginInstanceView() {
        return authenticationPluginInstanceView;
    }

    public AuthCredential getCredential() {
        return credential;
    }
}
