package com.cu.sso.server.authentication.domain;

/**
 * 认证轨迹：一次认证交互的一次性凭据。主流程只通过 traceId 与认证插件交互，
 * 认证成功后可被登录流程原子消费一次。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class AuthTrace {

    /** 认证轨迹 ID，begin_auth 时生成，作为一次认证交互的凭据。 */
    private String traceId;

    /** 认证插件 ID，例如 system_plugin_password。 */
    private String authenticationPluginId;

    /** 认证源 UUID（对应 authentication_plugin_instance 表）。 */
    private String authenticationPluginInstanceUuid;

    /** 认证源业务标识，由前端发起认证时传入。 */
    private String authenticationPluginInstanceId;

    /** 所属登录态 ID。 */
    private String loginStateId;

    /** 认证回调地址（跳转类认证使用）。 */
    private String redirectUri;

    /** 轨迹状态：PENDING、AUTHENTICATED、CONSUMED。 */
    private TraceStatus status;

    /** 认证返回的用户名。 */
    private String username;

    /** 认证返回的显示名。 */
    private String displayName;

    /** OIDC 的 openId；当前 Demo 无业务写入点，仅随实体持久化往返，属预留字段。 */
    private String openId;

    /** 认证匹配到的用户数字 ID。 */
    private Long userId;

    /** 创建轨迹时的登录态认证轮次，用于 undo 后拒绝旧轨迹。 */
    private int authEpoch;

    /** 认证是否成功。 */
    private boolean authSuccess;

    /** 创建时间（epoch 秒）。 */
    private long createdAt;

    /** 过期时间（epoch 秒），由 AppProperties.traceTtlSeconds 计算。 */
    private long expiresAt;

    public AuthTrace() {
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }

    public String getAuthenticationPluginId() {
        return authenticationPluginId;
    }

    public void setAuthenticationPluginId(String authenticationPluginId) {
        this.authenticationPluginId = authenticationPluginId;
    }

    public String getAuthenticationPluginInstanceUuid() {
        return authenticationPluginInstanceUuid;
    }

    public void setAuthenticationPluginInstanceUuid(String authenticationPluginInstanceUuid) {
        this.authenticationPluginInstanceUuid = authenticationPluginInstanceUuid;
    }

    public String getAuthenticationPluginInstanceId() {
        return authenticationPluginInstanceId;
    }

    public void setAuthenticationPluginInstanceId(String authenticationPluginInstanceId) {
        this.authenticationPluginInstanceId = authenticationPluginInstanceId;
    }

    public String getLoginStateId() {
        return loginStateId;
    }

    public void setLoginStateId(String loginStateId) {
        this.loginStateId = loginStateId;
    }

    public String getRedirectUri() {
        return redirectUri;
    }

    public void setRedirectUri(String redirectUri) {
        this.redirectUri = redirectUri;
    }

    public TraceStatus getStatus() {
        return status;
    }

    public void setStatus(TraceStatus status) {
        this.status = status;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getOpenId() {
        return openId;
    }

    public void setOpenId(String openId) {
        this.openId = openId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public int getAuthEpoch() {
        return authEpoch;
    }

    public void setAuthEpoch(int authEpoch) {
        this.authEpoch = authEpoch;
    }

    public boolean isAuthSuccess() {
        return authSuccess;
    }

    public void setAuthSuccess(boolean authSuccess) {
        this.authSuccess = authSuccess;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public long getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(long expiresAt) {
        this.expiresAt = expiresAt;
    }
}
