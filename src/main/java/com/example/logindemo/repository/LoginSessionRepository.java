package com.example.logindemo.repository;

import com.example.logindemo.model.LoginSession;

import java.util.Optional;

public interface LoginSessionRepository {

    void save(LoginSession session);

    Optional<LoginSession> findById(String sessionId);

    void update(LoginSession session);

    void deleteById(String sessionId);

    void touch(String sessionId, long newExpiresAt);
}
