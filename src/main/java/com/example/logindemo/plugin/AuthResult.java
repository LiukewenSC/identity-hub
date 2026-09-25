package com.example.logindemo.plugin;

/**
 * Result returned by InlineAuthenticationPlugin.authenticate()
 */
public class AuthResult {

    private boolean success;
    private String errorCode;
    private String errorMessage;
    private String username;
    private String userUuid;
    private String displayName;

    private AuthResult() {
    }

    public static AuthResult success(String username, String userUuid, String displayName) {
        AuthResult result = new AuthResult();
        result.success = true;
        result.username = username;
        result.userUuid = userUuid;
        result.displayName = displayName;
        return result;
    }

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
