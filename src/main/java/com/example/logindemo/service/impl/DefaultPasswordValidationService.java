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
 * Default implementation of PasswordValidationService.
 * Validates user credentials against UdAccount repository using BCrypt.
 */
@Service
public class DefaultPasswordValidationService implements PasswordValidationService {

    private final UdAccountRepository udAccountRepository;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public DefaultPasswordValidationService(UdAccountRepository udAccountRepository) {
        this.udAccountRepository = udAccountRepository;
    }

    @Override
    public PasswordValidateResult validatePassword(String username, String password) {
        // 1. Find user by username
        Optional<UdAccount> accountOpt = udAccountRepository.findByUsername(username);
        if (accountOpt.isEmpty()) {
            return PasswordValidateResult.failure(ErrorCode.USER_NOT_FOUND.getCode());
        }

        UdAccount account = accountOpt.get();

        // 2. Check user status
        if (account.isLocked()) {
            return PasswordValidateResult.failure(ErrorCode.USER_IS_LOCKED.getCode());
        }
        if (!account.isEnabled()) {
            return PasswordValidateResult.failure(ErrorCode.USER_IS_NOT_ENABLED.getCode());
        }
        if (account.isArchived()) {
            return PasswordValidateResult.failure(ErrorCode.USER_IS_ARCHIVED.getCode());
        }

        // 3. Validate password with BCrypt
        if (!passwordEncoder.matches(password, account.getPasswordHash())) {
            return PasswordValidateResult.failure(ErrorCode.USER_ERROR_PASSWORD.getCode());
        }

        // 4. Success
        return PasswordValidateResult.success(
                account.getUuid(),
                account.getUsername(),
                account.getDisplayName()
        );
    }
}
