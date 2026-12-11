package com.cu.identityhub.plugin.authentication.saml;

import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.core.cache.CacheEntry;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

/**
 * SAML 协议上下文的 scoped cache 实现：RelayState 哈希后作为业务 key。
 *
 * @author kewen
 * @since 2026-12-08
 */
public class CacheSamlAuthContextStore implements SamlAuthContextStore {

    /** 插件 scoped cache。 */
    private final Cache cache;

    /**
     * 构造上下文 Store。
     *
     * @param cache 绑定到 SAML 插件命名空间的缓存
     */
    public CacheSamlAuthContextStore(Cache cache) {
        this.cache = cache;
    }

    @Override
    public void save(SamlAuthContext context) {
        cache.put(key(context.getState()), context, Instant.ofEpochSecond(context.getExpiresAt()));
    }

    @Override
    public Optional<SamlAuthContext> findByState(String state) {
        return cache.get(key(state), SamlAuthContext.class).map(CacheEntry::value);
    }

    @Override
    public int consumeByState(String state) {
        return cache.getAndDelete(key(state), SamlAuthContext.class).isPresent() ? 1 : 0;
    }

    /** RelayState 是 bearer 值，使用 SHA-256 后进入 key。 */
    private String key(String state) {
        if (state == null || state.isBlank()) {
            throw new IllegalArgumentException("SAML RelayState must not be blank");
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(state.getBytes(StandardCharsets.UTF_8));
            return "state:" + Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
