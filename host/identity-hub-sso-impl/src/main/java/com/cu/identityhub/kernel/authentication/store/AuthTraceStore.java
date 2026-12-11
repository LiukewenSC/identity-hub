package com.cu.identityhub.kernel.authentication.store;

import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.cache.CacheKeyFactory;
import com.cu.identityhub.cache.PrefixedCache;
import com.cu.identityhub.kernel.authentication.domain.AuthTrace;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;

/**
 * 认证轨迹缓存 Store：轨迹回填使用 revision CAS。
 *
 * @author kewen
 * @since 2026-12-08
 */
@Component
public class AuthTraceStore {

    /** 绑定 sso:auth-trace 命名空间的缓存视图。 */
    private final PrefixedCache cache;

    /**
     * 构造轨迹 Store。
     *
     * @param cache 底层缓存
     * @param keyFactory key 工厂
     */
    public AuthTraceStore(Cache cache, CacheKeyFactory keyFactory) {
        this.cache = keyFactory.scoped(cache, "sso", "auth-trace", "0", "v1");
    }

    /**
     * 写入认证轨迹。
     *
     * @param trace 认证轨迹
     */
    public void save(AuthTrace trace) {
        cache.put(trace.getTraceId(), trace, Instant.ofEpochSecond(trace.getExpiresAt()));
    }

    /**
     * 按 ID 查询认证轨迹。
     *
     * @param traceId 轨迹 ID
     * @return 轨迹及 revision；不存在或已过期时返回空
     */
    public Optional<CacheEntry<AuthTrace>> findById(String traceId) {
        return cache.get(traceId, AuthTrace.class);
    }

    /**
     * 仅当 revision 匹配时替换轨迹。
     *
     * <p>revision 必须来自 {@link #findById(String)} 返回的 {@link CacheEntry#revision()}；
     * 替换成功后旧 revision 立即失效。返回 false 表示轨迹不存在、已过期或已被其他请求修改。</p>
     *
     * @param trace 新轨迹
     * @param revision 期望的 revision
     * @return 替换成功返回 true；轨迹不存在、已过期或 revision 不匹配返回 false
     */
    public boolean replace(AuthTrace trace, String revision) {
        return cache.replace(trace.getTraceId(), revision, trace,
                Instant.ofEpochSecond(trace.getExpiresAt()));
    }

    /**
     * 删除认证轨迹。
     *
     * @param traceId 轨迹 ID
     */
    public void deleteById(String traceId) {
        cache.delete(traceId);
    }
}
