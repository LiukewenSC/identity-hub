package com.cu.identityhub.plugin.application.oauth2.support;

import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.core.cache.CacheEntry;

import java.time.Instant;
import java.util.Optional;

/**
 * access token Store 的 scoped cache 实现：token 哈希并与插件标识一起进入 key，
 * 隔离不同应用插件签发的令牌。
 *
 * @author kewen
 * @since 2026-12-08
 */
public class CacheOAuth2AccessTokenStore implements OAuth2AccessTokenStore {

    /** 插件 scoped cache。 */
    private final Cache cache;

    /**
     * 构造 access token Store。
     *
     * @param cache 绑定到 OAuth2 协议支持命名空间的缓存
     */
    public CacheOAuth2AccessTokenStore(Cache cache) {
        this.cache = cache;
    }

    @Override
    public void save(OAuth2AccessToken token) {
        cache.put(key(token.getApplicationPluginId(), token.getToken()), token,
                Instant.ofEpochSecond(token.getExpiresAt()));
    }

    @Override
    public Optional<OAuth2AccessToken> findValid(String token, String applicationPluginId) {
        return cache.get(key(applicationPluginId, token), OAuth2AccessToken.class)
                .map(CacheEntry::value);
    }

    /** access token 是 bearer 凭据，使用 SHA-256 后进入 key。 */
    private String key(String applicationPluginId, String token) {
        return "token:" + applicationPluginId + ":" + OAuth2CacheKeys.sha256(token);
    }
}
