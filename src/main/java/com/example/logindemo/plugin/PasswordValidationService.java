package com.example.logindemo.plugin;

/**
 * 宿主侧密码校验 SPI 回调：密码插件把实际凭据校验委托给宿主应用实现，
 * 而不是由插件自身完成；对应 EO 的 PasswordAuthLoginService 模式。
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface PasswordValidationService {

    /** 校验用户名与密码；成功时返回用户身份，失败时返回错误码。 */
    PasswordValidateResult validatePassword(String username, String password);
}
