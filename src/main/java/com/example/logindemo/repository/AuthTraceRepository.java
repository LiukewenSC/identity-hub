package com.example.logindemo.repository;

import com.example.logindemo.model.AuthTrace;

import java.util.Optional;

public interface AuthTraceRepository {

    void save(AuthTrace trace);

    Optional<AuthTrace> findById(String traceId);

    int updateAuthResult(String traceId, String username, String userUuid,
                         String displayName, boolean authSuccess);

    /**
     * Atomically consume an authenticated trace. Returns affected row count.
     * Only succeeds if status=AUTHENTICATED and not expired.
     */
    int consumeTrace(String traceId);

    void deleteById(String traceId);
}
