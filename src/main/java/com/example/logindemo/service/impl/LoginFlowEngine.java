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
 * 登录状态机核心：从当前阶段向后推进，按需进入 2FA 或改密、跳过不需要的阶段；
 * 到达 LOGIN_COMPLETE 时创建或复用登录会话。非 Spring Bean，由调用方按请求实例化，
 * 算法复刻 EO 的 LoginFlowEngine.next()。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class LoginFlowEngine {

    /** 当前请求正在推进的登录态。 */
    private final LoginState loginState;

    /** 登录会话仓储，用于查询、更新与创建会话。 */
    private final LoginSessionRepository loginSessionRepository;

    /** 用户账号仓储，用于补齐会话中的用户名。 */
    private final UdAccountRepository udAccountRepository;

    /** 会话 cookie 读写器，会话建立后写入 cookie。 */
    private final SessionCookieManager sessionCookieManager;

    /** 当前 HTTP 请求，用于取客户端 IP。 */
    private final HttpServletRequest request;

    /** 当前 HTTP 响应，用于写会话 cookie。 */
    private final HttpServletResponse response;

    /** 新建或续期会话的有效期（秒），来自 AppProperties.sessionTtlSeconds。 */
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
     * 核心状态机推进：按 LoginStage 的声明顺序逐级推进；WAIT_STEP2_AUTHN 与
     * WAIT_CHANGE_PASSWORD 仅在对应判定为真时停留，否则跳过；到达 LOGIN_COMPLETE 时建立会话。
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

    /** Demo 恒返回 false（跳过 2FA）；真实实现可覆盖该方法。 */
    protected boolean needStep2Authn() {
        return false;
    }

    /** Demo 恒返回 false（跳过改密）；真实实现可覆盖该方法。 */
    protected boolean needChangePassword() {
        return false;
    }

    /**
     * 在 LOGIN_COMPLETE 阶段创建或复用登录会话：已有 bindSessionId 且会话存在时复用，
     * 追加本次认证源并刷新时间与过期时间；否则创建 SS_ 前缀的新会话并写入会话 cookie。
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
            // 会话不存在时继续走新建流程
        }

        // 创建新会话
        String sessionId = "SS_" + UUID.randomUUID().toString().replace("-", "");
        long now = Instant.now().getEpochSecond();

        // 从账号补齐用户名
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

    /** 取客户端 IP：优先 X-Forwarded-For 首个地址，否则回退 remoteAddr。 */
    private String getClientIp() {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
