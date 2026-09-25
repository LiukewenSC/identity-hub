package com.example.logindemo.service;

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
            return PasswordValidateResult.failure("USER_NOT_FOUND");
        }

        UdAccount account = accountOpt.get();

        // 2. Check user status
        if (account.isLocked()) {
            return PasswordValidateResult.failure("USER_IS_LOCKED");
        }
        if (!account.isEnabled()) {
            return PasswordValidateResult.failure("USER_IS_NOT_ENABLED");
        }
        if (account.isArchived()) {
            return PasswordValidateResult.failure("USER_IS_ARCHIVED");
        }

        // 3. Validate password with BCrypt
        if (!passwordEncoder.matches(password, account.getPasswordHash())) {
            return PasswordValidateResult.failure("USER_ERROR_PASSWORD");
        }

        // 4. Success
        return PasswordValidateResult.success(
                account.getUuid(),
                account.getUsername(),
                account.getDisplayName()
        );
    }
}
