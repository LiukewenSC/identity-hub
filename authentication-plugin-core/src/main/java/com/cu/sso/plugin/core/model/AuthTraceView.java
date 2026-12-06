package com.cu.sso.plugin.core.model;

/**
 * 认证轨迹的插件侧只读视图。
 * 视图刻意不提供 status 与 username、userUuid、displayName、openId、authSuccess
 * 等身份回填字段：轨迹状态由宿主核验后才会把该视图交给插件，
 * 身份字段是认证的输出，交给插件等于允许其读取上一条身份或伪造成功。
 *
 * @author kewen
 * @since 2026-12-06
 */
public final class AuthTraceView {

    /** 一次性认证轨迹 ID。 */
    private final String traceId;

    /** 轨迹所属登录态 ID。 */
    private final String loginStateId;

    /** 轨迹所属认证源实例对外标识。 */
    private final String authenticationPluginInstanceId;

    /** 轨迹所属认证源实例 UUID。 */
    private final String authenticationPluginInstanceUuid;

    /** 发起认证时携带的回调地址。 */
    private final String redirectUri;

    /** 轨迹创建时间，epoch 秒。 */
    private final long createdAt;

    /** 轨迹过期时间，epoch 秒。 */
    private final long expiresAt;

    public AuthTraceView(String traceId, String loginStateId, String authenticationPluginInstanceId,
                         String authenticationPluginInstanceUuid, String redirectUri,
                         long createdAt, long expiresAt) {
        this.traceId = traceId;
        this.loginStateId = loginStateId;
        this.authenticationPluginInstanceId = authenticationPluginInstanceId;
        this.authenticationPluginInstanceUuid = authenticationPluginInstanceUuid;
        this.redirectUri = redirectUri;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public String getTraceId() {
        return traceId;
    }

    public String getLoginStateId() {
        return loginStateId;
    }

    public String getAuthenticationPluginInstanceId() {
        return authenticationPluginInstanceId;
    }

    public String getAuthenticationPluginInstanceUuid() {
        return authenticationPluginInstanceUuid;
    }

    public String getRedirectUri() {
        return redirectUri;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public long getExpiresAt() {
        return expiresAt;
    }
}
