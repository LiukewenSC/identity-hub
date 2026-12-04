package com.example.logindemo.plugin;

/**
 * Host-side SPI callback for password validation.
 * The password plugin delegates actual credential verification to this service,
 * which is implemented by the host application (not the plugin).
 * This mirrors EO's PasswordAuthLoginService pattern.
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface PasswordValidationService {

    /** 校验用户名与密码；成功时返回用户身份，失败时返回错误码。 */
    PasswordValidateResult validatePassword(String username, String password);
}
