package com.example.logindemo.service.impl;

import com.example.logindemo.exception.ErrorCode;
import com.example.logindemo.model.UdAccount;
import com.example.logindemo.plugin.PasswordValidateResult;
import com.example.logindemo.plugin.PasswordValidationService;
import com.example.logindemo.repository.UdAccountRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * PasswordValidationService 的默认实现：基于 UdAccount 仓储与 BCrypt 校验用户凭据。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Service
public class DefaultPasswordValidationService implements PasswordValidationService {

    /** 用户账号仓储，按用户名加载账号。 */
    private final UdAccountRepository udAccountRepository;

    /** BCrypt 密码比对器。 */
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public DefaultPasswordValidationService(UdAccountRepository udAccountRepository) {
        this.udAccountRepository = udAccountRepository;
    }

    /** 依次检查账号存在性、锁定/启用/归档状态与 BCrypt 密码；任一失败返回对应错误码。 */
    @Override
    public PasswordValidateResult validatePassword(String username, String password) {
        // 1. 按用户名查询用户
        Optional<UdAccount> accountOpt = udAccountRepository.findByUsername(username);
        if (accountOpt.isEmpty()) {
            return PasswordValidateResult.failure(ErrorCode.USER_NOT_FOUND.getCode());
        }

        UdAccount account = accountOpt.get();

        // 2. 先排除不可用账号，避免对锁定、禁用或归档账号继续比对密码。
        if (account.isLocked()) {
            return PasswordValidateResult.failure(ErrorCode.USER_IS_LOCKED.getCode());
        }
        if (!account.isEnabled()) {
            return PasswordValidateResult.failure(ErrorCode.USER_IS_NOT_ENABLED.getCode());
        }
        if (account.isArchived()) {
            return PasswordValidateResult.failure(ErrorCode.USER_IS_ARCHIVED.getCode());
        }

        // 3. 数据库只保存 BCrypt 哈希，matches 会从哈希中取出盐并完成校验。
        if (!passwordEncoder.matches(password, account.getPasswordHash())) {
            return PasswordValidateResult.failure(ErrorCode.USER_ERROR_PASSWORD.getCode());
        }

        // 4. 校验成功后只返回插件需要的身份字段，不把密码哈希传到上层。
        return PasswordValidateResult.success(
                account.getUuid(),
                account.getUsername(),
                account.getDisplayName()
        );
    }
}
