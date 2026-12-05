package com.example.logindemo.plugin;

/**
 * InlineAuthenticationPlugin.authenticate() 返回的认证结果。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class AuthResult {

    /** 认证是否成功。 */
    private boolean success;

    /** 失败时的错误码。 */
    private String errorCode;

    /** 失败时的错误消息。 */
    private String errorMessage;

    /** 认证成功返回的用户名。 */
    private String username;

    /** 认证成功返回的用户 UUID。 */
    private String userUuid;

    /** 认证成功返回的显示名。 */
    private String displayName;

    /** 跳转型认证回调关联的 traceId。 */
    private String traceId;

    /** 跳转型认证回调关联的 loginStateId。 */
    private String loginStateId;

    private AuthResult() {
    }

    /** 构造认证成功结果，携带用户身份信息。 */
    public static AuthResult success(String username, String userUuid, String displayName) {
        return success(username, userUuid, displayName, null, null);
    }

    /** 构造跳转型认证成功结果，携带回调关联标识。 */
    public static AuthResult success(String username, String userUuid, String displayName,
                                     String traceId, String loginStateId) {
        AuthResult result = new AuthResult();
        result.success = true;
        result.username = username;
        result.userUuid = userUuid;
        result.displayName = displayName;
        result.traceId = traceId;
        result.loginStateId = loginStateId;
        return result;
    }

    /** 构造认证失败结果，携带错误码与消息。 */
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

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public String getUsername() {
        return username;
    }

    public String getUserUuid() {
        return userUuid;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getTraceId() {
        return traceId;
    }

    public String getLoginStateId() {
        return loginStateId;
    }
}
