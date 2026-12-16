package com.cu.identityhub.kernel.internalclient;

import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.cache.CacheKeyFactory;
import com.cu.identityhub.core.cache.CacheKeyHasher;
import com.cu.identityhub.cache.PrefixedCache;
import com.cu.identityhub.kernel.config.AppProperties;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 内部应用端内会话缓存：以端名隔离作用域，会话 ID 经摘要后作为键，绝对过期与 IdP 会话一致。
 *
 * @author kewen
 * @since 2026-12-11
 */
@Component
public class InternalAppSessionStore {

    /** 会话缓存视图（两端共用、键含端名）。 */
    private final PrefixedCache sessionCache;

    /** 会话 ID 摘要工具。 */
    private final CacheKeyHasher hasher;

    /**
     * 构造会话 Store。
     *
     * @param cache 底层缓存
     * @param keyFactory key 工厂
     * @param hasher 摘要工具
     * @param appProperties 应用配置（提供会话 TTL）
     * @throws IllegalStateException 会话 TTL 非正数时抛出
     */
    public InternalAppSessionStore(Cache cache, CacheKeyFactory keyFactory,
                                   CacheKeyHasher hasher, AppProperties appProperties) {
        this.sessionCache = keyFactory.scoped(cache, "internal-app", "session", "0", "v1");
        this.hasher = hasher;
        // TTL 在写入时按会话 expiresAt 计算，此处仅保留构造参数形态与登录会话一致。
        if (appProperties.getSessionTtlSeconds() <= 0) {
            throw new IllegalStateException("session TTL must be positive");
        }
    }

    /**
     * 写入端内会话。
     *
     * @param session 会话
     */
    public void save(InternalAppSession session) {
        sessionCache.put(key(session.getEnd(), session.getSessionId()), session,
                Instant.ofEpochSecond(session.getExpiresAt()));
    }

    /**
     * 按端与会话 ID 查询会话。
     *
     * @param end 登录端
     * @param sessionId 会话 ID
     * @return 会话；不存在或已过期时返回空
     */
    public Optional<InternalAppSession> find(InternalAppEnd end, String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return Optional.empty();
        }
        return sessionCache.get(key(end.name(), sessionId), InternalAppSession.class)
                .map(entry -> entry.value());
    }

    /**
     * 删除端内会话（登出）。
     *
     * @param end 登录端
     * @param sessionId 会话 ID
     */
    public void delete(InternalAppEnd end, String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }
        sessionCache.delete(key(end.name(), sessionId));
    }

    /** 计算缓存键：会话 ID 只存摘要，避免缓存泄漏时可直接复用会话凭据。 */
    private String key(String end, String sessionId) {
        return end + ":" + hasher.sha256(sessionId);
    }
}
