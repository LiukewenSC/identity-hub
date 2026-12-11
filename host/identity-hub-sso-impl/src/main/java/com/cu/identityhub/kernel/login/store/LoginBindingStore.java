package com.cu.identityhub.kernel.login.store;

import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.cache.CacheKeyFactory;
import com.cu.identityhub.cache.PrefixedCache;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * 登录态浏览器绑定 Store：缓存中只保存绑定令牌哈希。
 *
 * @author kewen
 * @since 2026-12-08
 */
@Component
public class LoginBindingStore {

    /** 绑定 sso:login-binding 命名空间的缓存视图。 */
    private final PrefixedCache cache;

    /**
     * 构造绑定 Store。
     *
     * @param cache 底层缓存
     * @param keyFactory key 工厂
     */
    public LoginBindingStore(Cache cache, CacheKeyFactory keyFactory) {
        this.cache = keyFactory.scoped(cache, "sso", "login-binding", "0", "v1");
    }

    /**
     * 写入绑定哈希。
     *
     * @param loginStateId 登录态 ID
     * @param tokenHash 绑定令牌哈希
     * @param expiresAt 绝对过期时间（epoch 秒）
     */
    public void save(String loginStateId, String tokenHash, long expiresAt) {
        cache.put(loginStateId, tokenHash, Instant.ofEpochSecond(expiresAt));
    }

    /**
     * 校验绑定哈希。
     *
     * @param loginStateId 登录态 ID
     * @param tokenHash 待校验的令牌哈希
     * @return 匹配且未过期返回 true
     */
    public boolean matches(String loginStateId, String tokenHash) {
        return cache.get(loginStateId, String.class)
                .map(entry -> tokenHash.equals(entry.value()))
                .orElse(false);
    }

    /**
     * 删除绑定。
     *
     * @param loginStateId 登录态 ID
     */
    public void delete(String loginStateId) {
        cache.delete(loginStateId);
    }
}
