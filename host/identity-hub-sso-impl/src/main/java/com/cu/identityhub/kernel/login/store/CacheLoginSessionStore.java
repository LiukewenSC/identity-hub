package com.cu.identityhub.kernel.login.store;

import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.cache.CacheKeyFactory;
import com.cu.identityhub.cache.CacheKeyHasher;
import com.cu.identityhub.cache.PrefixedCache;
import com.cu.identityhub.kernel.config.AppProperties;
import com.cu.identityhub.kernel.login.domain.LoginSession;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * 登录会话缓存 Store：session id 以 SHA-256 作为 key，并支持按用户批量失效。
 *
 * @author kewen
 * @since 2026-12-08
 */
@Component
public class CacheLoginSessionStore implements LoginSessionStore {

    /** 会话缓存视图。 */
    private final PrefixedCache sessionCache;

    /** 用户撤销时间戳缓存视图。 */
    private final PrefixedCache revocationCache;

    /** session id 摘要工具。 */
    private final CacheKeyHasher hasher;

    /** 撤销时间戳保留时长，覆盖最大会话 TTL。 */
    private final Duration revocationTtl;

    /**
     * 构造缓存会话 Store。
     *
     * @param cache 底层缓存
     * @param keyFactory key 工厂
     * @param hasher 摘要工具
     * @param appProperties 应用配置
     */
    public CacheLoginSessionStore(Cache cache, CacheKeyFactory keyFactory,
                             CacheKeyHasher hasher, AppProperties appProperties) {
        this.sessionCache = keyFactory.scoped(cache, "sso", "login-session", "0", "v1");
        this.revocationCache = keyFactory.scoped(cache, "sso", "user-revoked-before", "0", "v1");
        this.hasher = hasher;
        this.revocationTtl = Duration.ofSeconds(Math.max(1, appProperties.getSessionTtlSeconds()));
    }

    /**
     * 写入新会话。
     *
     * @param session 登录会话
     */
    public void save(LoginSession session) {
        sessionCache.put(key(session.getSessionId()), session, Instant.ofEpochSecond(session.getExpiresAt()));
    }

    /**
     * 按会话 ID 查询未过期且未撤销的会话。
     *
     * @param sessionId 会话 ID
     * @return 会话；不存在、已过期或已撤销时返回空
     */
    public Optional<LoginSession> findById(String sessionId) {
        Optional<CacheEntry<LoginSession>> entry = sessionCache.get(key(sessionId), LoginSession.class);
        if (entry.isEmpty()) {
            return Optional.empty();
        }
        LoginSession session = entry.get().value();
        if (isRevoked(session)) {
            deleteById(sessionId);
            return Optional.empty();
        }
        return Optional.of(session);
    }

    /**
     * 更新会话；已撤销的会话会被删除而不是写回。
     *
     * @param session 登录会话
     */
    public void update(LoginSession session) {
        if (isRevoked(session)) {
            deleteById(session.getSessionId());
            return;
        }
        sessionCache.put(key(session.getSessionId()), session, Instant.ofEpochSecond(session.getExpiresAt()));
    }

    /**
     * 刷新最近活跃时间并顺延过期时间。
     *
     * @param sessionId 会话 ID
     * @param newExpiresAt 新的绝对过期时间（epoch 秒）
     */
    public void touch(String sessionId, long newExpiresAt) {
        Optional<LoginSession> found = findById(sessionId);
        if (found.isEmpty()) {
            return;
        }
        LoginSession session = found.get();
        session.setTouchTime(Instant.now().getEpochSecond());
        session.setExpiresAt(newExpiresAt);
        sessionCache.put(key(sessionId), session, Instant.ofEpochSecond(newExpiresAt));
    }

    /**
     * 删除会话。
     *
     * @param sessionId 会话 ID
     */
    public void deleteById(String sessionId) {
        sessionCache.delete(key(sessionId));
    }

    /**
     * 使用户在此前创建的所有会话失效。
     *
     * @param userId 用户数字 ID
     */
    public void revokeAllForUser(long userId) {
        Instant now = Instant.now();
        revocationCache.put(String.valueOf(userId), now.getEpochSecond(), now.plus(revocationTtl));
    }

    /**
     * 判断会话是否已被用户级撤销标记覆盖。
     *
     * @param session 登录会话
     * @return 会话创建时间早于或等于撤销时间戳时返回 true
     */
    public boolean isRevoked(LoginSession session) {
        if (session.getUserId() == null) {
            return false;
        }
        return revocationCache.get(String.valueOf(session.getUserId()), Long.class)
                .map(CacheEntry::value)
                .map(revokedBefore -> session.getCreatedAt() <= revokedBefore)
                .orElse(false);
    }

    /** 计算 session key。 */
    private String key(String sessionId) {
        return hasher.sha256(sessionId);
    }
}
