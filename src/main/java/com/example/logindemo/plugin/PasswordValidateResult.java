package com.example.logindemo.plugin;

/**
 * Result of password validation from host-side SPI.
 *
 * @author kewen
 * @since 2026-09-25
 */
public class PasswordValidateResult {

    /** 校验是否成功。 */
    private boolean success;

    /** 校验成功对应的用户 UUID。 */
    private String userUuid;

    /** 校验成功对应的用户名。 */
    private String username;

    /** 校验成功对应的显示名。 */
    private String displayName;

    /** 校验失败时的错误码。 */
    private String errorCode;

    private PasswordValidateResult() {
    }

    /** 构造校验成功结果，携带用户身份信息。 */
    public static PasswordValidateResult success(String userUuid, String username, String displayName) {
        PasswordValidateResult result = new PasswordValidateResult();
        result.success = true;
        result.userUuid = userUuid;
        result.username = username;
        result.displayName = displayName;
        return result;
    }

    /** 构造校验失败结果，携带错误码。 */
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
