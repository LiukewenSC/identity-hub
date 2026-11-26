package com.example.logindemo.service.impl;

import com.example.logindemo.model.LoginSession;
import com.example.logindemo.model.LoginStage;
import com.example.logindemo.model.LoginState;
import com.example.logindemo.model.UdAccount;
import com.example.logindemo.repository.LoginSessionRepository;
import com.example.logindemo.repository.UdAccountRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * State machine core. NOT a Spring bean - instantiated per request.
 * Replicates EO's LoginFlowEngine.next() algorithm.
 */
public class LoginFlowEngine {

    private final LoginState loginState;
    private final LoginSessionRepository loginSessionRepository;
    private final UdAccountRepository udAccountRepository;
    private final SessionCookieManager sessionCookieManager;
    private final HttpServletRequest request;
    private final HttpServletResponse response;
    private final int sessionTtlSeconds;

    public LoginFlowEngine(LoginState loginState,
                           LoginSessionRepository loginSessionRepository,
                           UdAccountRepository udAccountRepository,
                           SessionCookieManager sessionCookieManager,
                           HttpServletRequest request,
                           HttpServletResponse response,
                           int sessionTtlSeconds) {
        this.loginState = loginState;
        this.loginSessionRepository = loginSessionRepository;
        this.udAccountRepository = udAccountRepository;
        this.sessionCookieManager = sessionCookieManager;
        this.request = request;
        this.response = response;
        this.sessionTtlSeconds = sessionTtlSeconds;
    }

    /**
     * Core state machine progression. Loops through stages, asking each if it's needed.
     * Skips stages that aren't required. On LOGIN_COMPLETE, creates/reuses session.
     */
    public LoginStage next(LoginStage currentStage) {
        if (LoginStage.isComplete(currentStage) || LoginStage.isFinal(currentStage)) {
            return currentStage;
        }

        LoginStage current = currentStage;
        while (true) {
            LoginStage nextStage = LoginStage.next(current);

            if (LoginStage.isFinal(nextStage)) {
                return nextStage;
            }

            if (LoginStage.isComplete(nextStage)) {
                initLoginSession();
                return nextStage;
            }

            if (nextStage == LoginStage.WAIT_STEP2_AUTHN) {
                if (needStep2Authn()) {
                    loginState.setRequire2Fa(true);
                    return nextStage;
                } else {
                    current = nextStage;
                    continue;
                }
            }

            if (nextStage == LoginStage.WAIT_CHANGE_PASSWORD) {
                if (needChangePassword()) {
                    loginState.setRequireSetPassword(true);
                    return nextStage;
                } else {
                    current = nextStage;
                    continue;
                }
            }

            current = nextStage;
        }
    }

    /** Demo: always returns false (skip 2FA). Override for real implementation. */
    protected boolean needStep2Authn() {
        return false;
    }

    /** Demo: always returns false (skip change password). Override for real implementation. */
    protected boolean needChangePassword() {
        return false;
    }

    /**
     * Create or reuse login session on LOGIN_COMPLETE.
     */
    private void initLoginSession() {
        if (loginState.getBindSessionId() != null) {
            Optional<LoginSession> existing = loginSessionRepository.findById(loginState.getBindSessionId());
            if (existing.isPresent()) {
                LoginSession session = existing.get();
                List<String> authIds = session.getFinishAuthIds() != null
                        ? new ArrayList<>(session.getFinishAuthIds()) : new ArrayList<>();
                if (loginState.getStep1AuthnSourceUuid() != null) {
                    authIds.add(loginState.getStep1AuthnSourceUuid());
                }
                session.setFinishAuthIds(authIds);
                session.setLastLoginTime(Instant.now().getEpochSecond());
                session.setLastLoginIp(getClientIp());
                session.setTouchTime(Instant.now().getEpochSecond());
                session.setExpiresAt(Instant.now().getEpochSecond() + sessionTtlSeconds);
                loginSessionRepository.update(session);
                sessionCookieManager.writeSessionCookie(response, session.getSessionId());
                return;
            }
            // If session not found, fall through to create new
        }

        // Create new session
        String sessionId = "SS_" + UUID.randomUUID().toString().replace("-", "");
        long now = Instant.now().getEpochSecond();

        // Look up username from account
        String username = null;
        if (loginState.getUdAccountUuid() != null) {
            Optional<UdAccount> accountOpt = udAccountRepository.findByUuid(loginState.getUdAccountUuid());
            if (accountOpt.isPresent()) {
                username = accountOpt.get().getUsername();
            }
        }

        List<String> authIds = new ArrayList<>();
        if (loginState.getStep1AuthnSourceUuid() != null) {
            authIds.add(loginState.getStep1AuthnSourceUuid());
        }

        LoginSession session = new LoginSession();
        session.setSessionId(sessionId);
        session.setUdAccountUuid(loginState.getUdAccountUuid());
        session.setUsername(username);
        session.setFinishAuthIds(authIds);
        session.setSecurityLevel(5);
        session.setFirstLoginIp(getClientIp());
        session.setLastLoginIp(getClientIp());
        session.setFirstLoginTime(now);
        session.setLastLoginTime(now);
        session.setTouchTime(now);
        session.setCreatedAt(now);
        session.setExpiresAt(now + sessionTtlSeconds);
        loginSessionRepository.save(session);

        loginState.setBindSessionId(sessionId);
        sessionCookieManager.writeSessionCookie(response, sessionId);
    }

    private String getClientIp() {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
