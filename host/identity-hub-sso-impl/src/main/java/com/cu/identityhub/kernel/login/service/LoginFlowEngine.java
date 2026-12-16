package com.cu.identityhub.kernel.login.service;

import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.kernel.login.domain.LoginSession;
import com.cu.identityhub.kernel.login.domain.LoginStage;
import com.cu.identityhub.kernel.login.domain.LoginState;
import com.cu.identityhub.kernel.login.error.LoginErrors;
import com.cu.identityhub.kernel.login.store.LoginSessionStore;
import com.cu.identityhub.host.audit.AuditClientIp;
import com.cu.identityhub.host.userdirectory.UserView;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import jakarta.servlet.http.HttpServletRequest;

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

    /** 会话 CAS 更新的最大尝试次数：冲突时重读快照重放变更，超过上限拒绝本次完成。 */
    private static final int MAX_SESSION_UPDATE_ATTEMPTS = 3;

    /** 当前请求正在推进的登录态。 */
    private final LoginState loginState;

    /** 登录会话仓储，用于查询、更新与创建会话。 */
    private final LoginSessionStore loginSessionStore;

    /** 用户身份目录，用于补齐会话中的用户名。 */
    private final UserDirectory userDirectory;

    /** 当前 HTTP 请求，用于取客户端 IP。 */
    private final HttpServletRequest request;

    /** 新建或续期会话的有效期（秒），来自 AppProperties.sessionTtlSeconds。 */
    private final int sessionTtlSeconds;

    /** 本次推进需要写回的会话 ID，由调用方在事务提交后写入 Cookie。 */
    private String sessionIdToWrite;

    public LoginFlowEngine(LoginState loginState,
                           LoginSessionStore loginSessionStore,
                           UserDirectory userDirectory,
                           HttpServletRequest request,
                           int sessionTtlSeconds) {
        this.loginState = loginState;
        this.loginSessionStore = loginSessionStore;
        this.userDirectory = userDirectory;
        this.request = request;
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

    /** 返回本次状态机推进需要写回的会话 ID，未建立会话时返回 null。 */
    public String getSessionIdToWrite() {
        return sessionIdToWrite;
    }

    /**
     * 是否需要在第二步停留：应用要求第二步（创建登录态时的快照），
     * 且当前绑定会话尚未完成过第二步时才需要。
     * 把判定放在引擎内而不是两个调用点各算一遍，是因为 SSO 复用与全新登录
     * 共用同一推进逻辑，判定漂移会导致一处补第二步、另一处放行。
     * 已绑定的旧会话若已证明持有因子（第二步来源非空），本次登录无需重复补做；
     * 发布前建立的存量会话该字段为空，默认按未完成处理，方向偏严但安全。
     *
     * @return 需要停留在第二步阶段时返回 true
     */
    protected boolean needStep2Authn() {
        if (!loginState.isRequireSecondAuth()) {
            return false;
        }
        if (loginState.getBindSessionId() != null) {
            Optional<CacheEntry<LoginSession>> bound = loginSessionStore.findById(loginState.getBindSessionId());
            if (bound.isPresent() && bound.get().value().getSecondAuthnSourceId() != null) {
                return false;
            }
        }
        return true;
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
        // 会话更新走 revision CAS：并发登录命中同一会话时只有一方能写成功，失败方重读
        // 最新快照并重放本次变更（有界 3 次），避免后写者静默冲掉先写者的认证来源；
        // 每次重试都从全新快照计算列表，防止在已追加过的对象上重复追加。
        if (loginState.getBindSessionId() != null) {
            for (int attempt = 0; attempt < MAX_SESSION_UPDATE_ATTEMPTS; attempt++) {
                Optional<CacheEntry<LoginSession>> existing = loginSessionStore.findById(loginState.getBindSessionId());
                if (existing.isEmpty()) {
                    break;
                }
                CacheEntry<LoginSession> entry = existing.get();
                LoginSession session = entry.value();
                // 复制已有认证源列表后再追加，避免直接修改仓储返回的列表对象。
                List<String> authIds = session.getFinishAuthIds() != null
                        ? new ArrayList<>(session.getFinishAuthIds()) : new ArrayList<>();
                if (loginState.getStep1AuthnSourceId() != null) {
                    authIds.add(loginState.getStep1AuthnSourceId());
                }
                if (loginState.getStep2AuthnSourceId() != null) {
                    authIds.add(loginState.getStep2AuthnSourceId());
                }
                session.setFinishAuthIds(authIds);
                // 会话的两步来源是 SSO 复用判定的依据，必须随登录完成同步回写：
                // 第一步来源只在缺失时补齐（存量会话无此记录），避免覆盖真正的第一步来源；
                // 第二步来源在本次补完后写入，之后访问其他要求应用不再重复补做。
                if (session.getFirstAuthnSourceId() == null) {
                    session.setFirstAuthnSourceId(loginState.getStep1AuthnSourceId());
                }
                if (loginState.getStep2AuthnSourceId() != null) {
                    session.setSecondAuthnSourceId(loginState.getStep2AuthnSourceId());
                }
                session.setLastLoginTime(Instant.now().getEpochSecond());
                session.setLastLoginIp(getClientIp());
                session.setTouchTime(Instant.now().getEpochSecond());
                session.setExpiresAt(Instant.now().getEpochSecond() + sessionTtlSeconds);
                if (loginSessionStore.update(session, entry.revision())) {
                    sessionIdToWrite = session.getSessionId();
                    return;
                }
            }
            if (loginSessionStore.findById(loginState.getBindSessionId()).isPresent()) {
                // 会话仍存在但 CAS 连续冲突：重放耗尽也不能静默覆盖别人的更新，按既有
                // 登录态 CAS 失败口径拒绝本次完成，留待调用方重新发起登录。
                throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED,
                        "login session update conflict");
            }
            // 绑定的会话已过期或不存在时，不能继续复用，转入下面的新建会话流程。
        }

        // 新会话使用 SS_ 前缀 + 无连字符 UUID，避免把登录态 ID 当作会话 ID。
        String sessionId = "SS_" + UUID.randomUUID().toString().replace("-", "");
        long now = Instant.now().getEpochSecond();

        // 会话冗余保存用户名，避免每次读取会话都要关联查询账号；账号不存在时保持 null。
        String username = null;
        if (loginState.getUserId() != null) {
            Optional<UserView> accountOpt = userDirectory.findById(loginState.getUserId());
            if (accountOpt.isPresent()) {
                username = accountOpt.get().getUsername();
            }
        }

        // 记录本次登录实际使用的第一步与第二步认证源，供会话审计与后续安全判断使用；
        // 两步合并进同一个列表是审计口径，具体步骤归属另由下面的命名来源字段承担。
        List<String> authIds = new ArrayList<>();
        if (loginState.getStep1AuthnSourceId() != null) {
            authIds.add(loginState.getStep1AuthnSourceId());
        }
        if (loginState.getStep2AuthnSourceId() != null) {
            authIds.add(loginState.getStep2AuthnSourceId());
        }

        LoginSession session = new LoginSession();
        session.setSessionId(sessionId);
        session.setUserId(loginState.getUserId());
        session.setUsername(username);
        session.setFinishAuthIds(authIds);
        // 来源字段必须在会话落库时一并写入：SSO 复用判定只看已存会话，
        // 若等到下一次登录再追溯，登录态早已消费而无从查证完成过哪一步。
        session.setFirstAuthnSourceId(loginState.getStep1AuthnSourceId());
        session.setSecondAuthnSourceId(loginState.getStep2AuthnSourceId());
        session.setSecurityLevel(5);
        session.setFirstLoginIp(getClientIp());
        session.setLastLoginIp(getClientIp());
        session.setFirstLoginTime(now);
        session.setLastLoginTime(now);
        session.setTouchTime(now);
        session.setCreatedAt(now);
        session.setExpiresAt(now + sessionTtlSeconds);
        loginSessionStore.save(session);

        // 会话落库后才回写登录态绑定关系，并让浏览器持有新会话 cookie。
        loginState.setBindSessionId(sessionId);
        sessionIdToWrite = sessionId;
    }

    /** 取客户端 IP：优先 X-Forwarded-For 首个地址，否则回退 remoteAddr。 */
    private String getClientIp() {
        return AuditClientIp.resolve(request.getHeader("X-Forwarded-For"), request.getRemoteAddr());
    }
}
