package com.cu.identityhub.plugin.application.oauth2.support;

import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.core.cache.CacheEntry;

import java.time.Instant;
import java.util.Optional;

/**
 * 授权码 Store 的 scoped cache 实现：授权码哈希并与应用插件标识一起作为 key，
 * 消费使用原子 {@code getAndDelete}，保证同一授权码只有一个请求能成功兑换。
 *
 * @author kewen
 * @since 2026-12-08
 */
public class CacheOAuth2AuthorizationCodeStore implements OAuth2AuthorizationCodeStore {

    /** 插件 scoped cache。 */
    private final Cache cache;

    /**
     * 构造授权码 Store。
     *
     * @param cache 绑定到 OAuth2 协议支持命名空间的缓存
     */
    public CacheOAuth2AuthorizationCodeStore(Cache cache) {
        this.cache = cache;
    }

    @Override
    public void save(OAuth2AuthorizationCode code) {
        cache.put(key(code.getApplicationPluginId(), code.getCode()), code,
                Instant.ofEpochSecond(code.getExpiresAt()));
    }

    @Override
    public Optional<OAuth2AuthorizationCode> find(String code, String applicationPluginId) {
        return cache.get(key(applicationPluginId, code), OAuth2AuthorizationCode.class)
                .map(CacheEntry::value);
    }

    @Override
    public Optional<OAuth2AuthorizationCode> consume(String code, String applicationPluginId) {
        return cache.getAndDelete(key(applicationPluginId, code), OAuth2AuthorizationCode.class);
    }

    /** 授权码是 bearer 凭据，使用 SHA-256 后进入 key；插件标识用于隔离命名空间。 */
    private String key(String applicationPluginId, String code) {
        return "code:" + applicationPluginId + ":" + OAuth2CacheKeys.sha256(code);
    }
}
