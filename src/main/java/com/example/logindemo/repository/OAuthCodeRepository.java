package com.example.logindemo.repository;

import com.example.logindemo.model.OAuthCode;

import java.util.Optional;

public interface OAuthCodeRepository {

    void save(OAuthCode code);

    /**
     * Atomically consume an authorization code: SELECT then DELETE within a transaction.
     * Returns the code data if valid and not expired, empty otherwise.
     */
    Optional<OAuthCode> consumeCode(String code);
}
