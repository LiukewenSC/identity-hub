package com.example.logindemo.plugin;

/**
 * Result returned by InlineAuthenticationPlugin.authenticate()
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

    private AuthResult() {
    }

    /** 构造认证成功结果，携带用户身份信息。 */
    public static AuthResult success(String username, String userUuid, String displayName) {
        AuthResult result = new AuthResult();
        result.success = true;
        result.username = username;
        result.userUuid = userUuid;
        result.displayName = displayName;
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
}
