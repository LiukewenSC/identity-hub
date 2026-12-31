package com.cu.identityhub.cache.internal;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * 缓存配置：绑定 identity-hub.cache.*。
 *
 * @author kewen
 * @since 2026-12-08
 */
// Bean 只由 CacheConfiguration 的 @EnableConfigurationProperties 注册；
// 额外 @Component 会埋同类型双 Bean 陷阱，故在此显式不用组件扫描注解。
@Validated
@ConfigurationProperties(prefix = "identity-hub.cache")
public class CacheProperties {

    /** 缓存实现类型；缺失或非法时启动失败。 */
    @NotNull
    private CacheProvider provider;

    /** 全局 key 前缀，默认 ih。 */
    private String keyPrefix = "ih";

    /** PII key 的 HMAC 密钥；为空时禁止使用 HMAC key。 */
    private String keyHmacSecret = "";

    /** 内存缓存配置。 */
    private final Memory memory = new Memory();

    public CacheProvider getProvider() {
        return provider;
    }

    public void setProvider(CacheProvider provider) {
        this.provider = provider;
    }

    public String getKeyPrefix() {
        return keyPrefix;
    }

    public void setKeyPrefix(String keyPrefix) {
        this.keyPrefix = keyPrefix;
    }

    public String getKeyHmacSecret() {
        return keyHmacSecret;
    }

    public void setKeyHmacSecret(String keyHmacSecret) {
        this.keyHmacSecret = keyHmacSecret;
    }

    public Memory getMemory() {
        return memory;
    }

    /**
     * 内存缓存配置。
     *
     * @author kewen
     * @since 2026-12-08
     */
    public static class Memory {

        /** 最大条目数；达到上限时拒绝新写入。 */
        private int maxEntries = 10_000;

        public int getMaxEntries() {
            return maxEntries;
        }

        public void setMaxEntries(int maxEntries) {
            this.maxEntries = maxEntries;
        }
    }
}
