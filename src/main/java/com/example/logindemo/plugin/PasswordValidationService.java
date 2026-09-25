package com.example.logindemo.plugin;

/**
 * Host-side SPI callback for password validation.
 * The password plugin delegates actual credential verification to this service,
 * which is implemented by the host application (not the plugin).
 * This mirrors EO's PasswordAuthLoginService pattern.
 */
public interface PasswordValidationService {

    PasswordValidateResult validatePassword(String username, String password);
}
