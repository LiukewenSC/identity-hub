package com.example.logindemo.repository;

import com.example.logindemo.model.OAuthCode;

import java.util.Optional;

/**
 * OAuth 授权码仓储：oauth_code 表的写入与一次性消费。
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface OAuthCodeRepository {

    /** 保存新授权码。 */
    void save(OAuthCode code);

    /**
     * Atomically consume an authorization code: SELECT then DELETE within a transaction.
     * Returns the code data if valid and not expired, empty otherwise.
     */
    Optional<OAuthCode> consumeCode(String code);
}
