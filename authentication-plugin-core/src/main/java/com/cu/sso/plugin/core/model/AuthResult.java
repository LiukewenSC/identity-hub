package com.cu.sso.plugin.core.model;

/**
 * 认证插件返回给宿主的认证结果。
 * 插件只表达"认证出了谁"或"为什么没认证成功"；
 * traceId 与 loginStateId 由宿主在核验轨迹后回填。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class AuthResult {

    /** 认证是否成功。 */
    private boolean success;

    /** 失败时的契约语义分类，供宿主映射错误码与日志级别。 */
    private PluginErrorCode pluginErrorCode;

    /** 失败时对外错误码。 */
    private String errorCode;

    /** 失败时的错误消息。 */
    private String errorMessage;

    /** 认证成功返回的用户名。 */
    private String username;

    /** 认证成功返回的用户数字 ID。 */
    private long userId;

    /** 认证成功返回的对外工号。 */
    private String employeeNo;

    /** 认证成功返回的显示名。 */
    private String displayName;

    /** 协议主体：OIDC 的 sub、SAML 的 NameID；由宿主写入认证轨迹的开放标识列。 */
    private String externalSubject;

    /** 跳转型认证回调关联的 traceId，由宿主回填。 */
    private String traceId;

    /** 跳转型认证回调关联的 loginStateId，由宿主回填。 */
    private String loginStateId;

    private AuthResult() {
    }

    /** 构造认证成功结果，携带用户数字 ID、工号和显示名。 */
    public static AuthResult success(String username, long userId, String employeeNo, String displayName) {
        AuthResult result = new AuthResult();
        result.success = true;
        result.username = username;
        result.userId = userId;
        result.employeeNo = employeeNo;
        result.displayName = displayName;
        return result;
    }

    /** 构造跳转型认证成功结果，携带回调关联标识。 */
    public static AuthResult success(String username, long userId, String employeeNo, String displayName,
                                     String traceId, String loginStateId) {
        AuthResult result = success(username, userId, employeeNo, displayName);
        result.traceId = traceId;
        result.loginStateId = loginStateId;
        return result;
    }

    /** 按契约分类构造失败结果，对外错误码取该分类默认值。 */
    public static AuthResult failure(PluginErrorCode pluginErrorCode, String errorMessage) {
        return failure(pluginErrorCode, pluginErrorCode.getDefaultCode(), errorMessage);
    }

    /** 按契约分类与对外错误码构造失败结果。 */
    public static AuthResult failure(PluginErrorCode pluginErrorCode, String errorCode, String errorMessage) {
        AuthResult result = new AuthResult();
        result.success = false;
        result.pluginErrorCode = pluginErrorCode;
        result.errorCode = errorCode == null ? pluginErrorCode.getDefaultCode() : errorCode;
        result.errorMessage = errorMessage;
        return result;
    }

    /**
     * 按既有对外错误码构造失败结果。
     * 用于插件转述宿主回调能力的失败，例如凭据校验返回的密码错误码。
     */
    public static AuthResult failure(String errorCode, String errorMessage) {
        AuthResult result = new AuthResult();
        result.success = false;
        result.errorCode = errorCode;
        result.errorMessage = errorMessage;
        return result;
    }

    public boolean isSuccess() {
        return success;
    }

    public PluginErrorCode getPluginErrorCode() {
        return pluginErrorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public String getUsername() {
        return username;
    }

    public long getUserId() {
        return userId;
    }

    public String getEmployeeNo() {
        return employeeNo;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getExternalSubject() {
        return externalSubject;
    }

    public void setExternalSubject(String externalSubject) {
        this.externalSubject = externalSubject;
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }

    public String getLoginStateId() {
        return loginStateId;
    }

    public void setLoginStateId(String loginStateId) {
        this.loginStateId = loginStateId;
    }
}
