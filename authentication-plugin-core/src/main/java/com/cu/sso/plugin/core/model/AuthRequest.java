package com.cu.sso.plugin.core.model;

/**
 * 传给 InlineAuthenticationPlugin.authenticate() 的认证请求对象。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class AuthRequest {

    /** 本次认证轨迹 ID，由宿主核验轨迹后使用。 */
    private String traceId;

    /** 当前认证插件实例及其插件配置。 */
    private AuthenticationPluginInstanceView authenticationPluginInstanceView;

    /** 用户名。 */
    private String username;

    /** 明文密码，仅在内存中传递。 */
    private String password;

    public AuthRequest() {
    }

    public AuthRequest(String traceId, AuthenticationPluginInstanceView authenticationPluginInstanceView,
                       String username, String password) {
        this.traceId = traceId;
        this.authenticationPluginInstanceView = authenticationPluginInstanceView;
        this.username = username;
        this.password = password;
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }

    public AuthenticationPluginInstanceView getAuthenticationPluginInstanceView() {
        return authenticationPluginInstanceView;
    }

    public void setAuthenticationPluginInstanceView(
            AuthenticationPluginInstanceView authenticationPluginInstanceView) {
        this.authenticationPluginInstanceView = authenticationPluginInstanceView;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}
