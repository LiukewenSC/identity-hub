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
        // 已完成或已结束的登录态不再推进，避免重复建立会话或改变终态。
        if (LoginStage.isComplete(currentStage) || LoginStage.isFinal(currentStage)) {
            return currentStage;
        }

        LoginStage current = currentStage;
        while (true) {
            // 始终按枚举声明顺序取下一阶段，不在当前阶段上直接执行认证。
            LoginStage nextStage = LoginStage.next(current);

            if (LoginStage.isFinal(nextStage)) {
                return nextStage;
            }

            if (LoginStage.isComplete(nextStage)) {
                // 进入完成阶段前必须先建立会话，随后由调用方持久化最终阶段。
                initLoginSession();
                return nextStage;
            }

            if (nextStage == LoginStage.WAIT_STEP2_AUTHN) {
                if (needStep2Authn()) {
                    // 需要二次认证时停留并记录标记，等待后续二次认证流程。
                    loginState.setRequire2Fa(true);
                    return nextStage;
                } else {
                    // 不需要二次认证时仅把游标移到该阶段，继续判断改密阶段。
                    current = nextStage;
                    continue;
                }
            }

            if (nextStage == LoginStage.WAIT_CHANGE_PASSWORD) {
                if (needChangePassword()) {
                    // 需要强制改密时停留并记录标记，等待用户完成改密。
                    loginState.setRequireSetPassword(true);
                    return nextStage;
                } else {
                    // 不需要改密时跳过该阶段，继续向 LOGIN_COMPLETE 推进。
                    current = nextStage;
                    continue;
                }
            }

            // 普通阶段不在此停留，直接继续扫描后续需要处理的阶段。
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
        // 优先复用登录态已绑定的会话，典型场景是携带有效 cookie 再次发起 SSO 登录。
        if (loginState.getBindSessionId() != null) {
            Optional<LoginSession> existing = loginSessionRepository.findById(loginState.getBindSessionId());
            if (existing.isPresent()) {
                LoginSession session = existing.get();
                // 复制已有认证源列表后再追加，避免直接修改仓储返回的列表对象。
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
            // 绑定的会话已过期或不存在时，不能继续复用，转入下面的新建会话流程。
        }

        // 新会话使用 SS_ 前缀 + 无连字符 UUID，避免把登录态 ID 当作会话 ID。
        String sessionId = "SS_" + UUID.randomUUID().toString().replace("-", "");
        long now = Instant.now().getEpochSecond();

        // 会话冗余保存用户名，避免每次读取会话都要关联查询账号；账号不存在时保持 null。
        String username = null;
        if (loginState.getUdAccountUuid() != null) {
            Optional<UdAccount> accountOpt = udAccountRepository.findByUuid(loginState.getUdAccountUuid());
            if (accountOpt.isPresent()) {
                username = accountOpt.get().getUsername();
            }
        }

        // 记录本次登录实际使用的第一步认证源，供会话审计或后续安全判断使用。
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

        // 会话落库后才回写登录态绑定关系，并让浏览器持有新会话 cookie。
        loginState.setBindSessionId(sessionId);
        sessionCookieManager.writeSessionCookie(response, sessionId);
    }

    /** 取客户端 IP：优先 X-Forwarded-For 首个地址，否则回退 remoteAddr。 */
    private String getClientIp() {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            // 反向代理通常把原始客户端写在第一个地址，后面才是各级代理。
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
