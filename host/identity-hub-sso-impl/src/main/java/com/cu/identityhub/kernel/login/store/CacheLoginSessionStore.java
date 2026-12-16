package com.cu.identityhub.kernel.login.store;

import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.cache.CacheKeyFactory;
import com.cu.identityhub.core.cache.CacheKeyHasher;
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
    public Optional<CacheEntry<LoginSession>> findById(String sessionId) {
        Optional<CacheEntry<LoginSession>> entry = sessionCache.get(key(sessionId), LoginSession.class);
        if (entry.isEmpty()) {
            return Optional.empty();
        }
        if (isRevoked(entry.get().value())) {
            deleteById(sessionId);
            return Optional.empty();
        }
        return entry;
    }

    /**
     * 仅当 revision 匹配时更新会话；已撤销的会话会被删除而不是写回。
     *
     * @param session  登录会话
     * @param revision 读取时返回的 revision
     * @return 替换成功返回 true；不存在、已过期、已撤销或 revision 不匹配返回 false
     */
    public boolean update(LoginSession session, String revision) {
        if (isRevoked(session)) {
            deleteById(session.getSessionId());
            return false;
        }
        return sessionCache.replace(key(session.getSessionId()), revision, session,
                Instant.ofEpochSecond(session.getExpiresAt()));
    }

    /**
     * 仅当 revision 匹配时刷新最近活跃时间并顺延过期时间（调用方先在快照上改好字段）。
     *
     * @param session  已改好 touchTime/expiresAt 的会话快照
     * @param revision 读取时返回的 revision
     * @return 替换成功返回 true；不存在、已过期、已撤销或 revision 不匹配返回 false
     */
    public boolean touch(LoginSession session, String revision) {
        return update(session, revision);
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
