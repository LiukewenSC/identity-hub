package com.example.logindemo.plugin;

/**
 * Result of password validation from host-side SPI.
 */
public class PasswordValidateResult {

    private boolean success;
    private String userUuid;
    private String username;
    private String displayName;
    private String errorCode;

    private PasswordValidateResult() {
    }

    public static PasswordValidateResult success(String userUuid, String username, String displayName) {
        PasswordValidateResult result = new PasswordValidateResult();
        result.success = true;
        result.userUuid = userUuid;
        result.username = username;
        result.displayName = displayName;
        return result;
    }

    public static PasswordValidateResult failure(String errorCode) {
        PasswordValidateResult result = new PasswordValidateResult();
        result.success = false;
        result.errorCode = errorCode;
        return result;
    }

    public boolean isSuccess() {
        return success;
    }

    public String getUserUuid() {
        return userUuid;
    }

    public String getUsername() {
        return username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
