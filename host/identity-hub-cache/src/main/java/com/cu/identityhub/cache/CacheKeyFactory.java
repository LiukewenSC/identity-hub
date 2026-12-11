package com.cu.identityhub.cache;

import com.cu.identityhub.core.cache.Cache;

import java.util.regex.Pattern;

/**
 * 缓存 key 工厂：按 {@code ih:domain:component:tenant:version:} 绑定命名空间。
 *
 * @author kewen
 * @since 2026-12-08
 */
public final class CacheKeyFactory {

    /** 命名空间段允许的字符。 */
    private static final Pattern SEGMENT_PATTERN = Pattern.compile("[A-Za-z0-9._~-]+");

    /** 全局 key 前缀。 */
    private final String globalPrefix;

    /**
     * 使用全局前缀构造工厂。
     *
     * @param globalPrefix 全局前缀；空白时使用 ih
     */
    public CacheKeyFactory(String globalPrefix) {
        this.globalPrefix = normalizeGlobalPrefix(globalPrefix);
    }

    /**
     * 创建绑定到指定命名空间的缓存视图。
     *
     * @param delegate 底层缓存
     * @param domain 逻辑域，例如 sso、authn-plugin、app-plugin
     * @param component 组件或插件标识
     * @param tenant 租户；空白时使用 0
     * @param version 数据版本；空白时使用 v1
     * @return 绑定前缀的缓存视图
     */
    public PrefixedCache scoped(Cache delegate, String domain, String component, String tenant, String version) {
        String effectiveTenant = tenant == null || tenant.isBlank() ? "0" : tenant;
        String effectiveVersion = version == null || version.isBlank() ? "v1" : version;
        String prefix = globalPrefix
                + ":" + segment(domain, "domain")
                + ":" + segment(component, "component")
                + ":" + segment(effectiveTenant, "tenant")
                + ":" + segment(effectiveVersion, "version")
                + ":";
        return new PrefixedCache(delegate, prefix);
    }

    /**
     * 返回当前全局前缀。
     *
     * @return 全局前缀
     */
    public String globalPrefix() {
        return globalPrefix;
    }

    /** 规范化全局前缀。 */
    private String normalizeGlobalPrefix(String value) {
        if (value == null || value.isBlank()) {
            return "ih";
        }
        String trimmed = value.trim();
        if (!SEGMENT_PATTERN.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("Invalid cache key prefix: " + value);
        }
        return trimmed;
    }

    /** 校验命名空间段。 */
    private String segment(String value, String field) {
        if (value == null || value.isBlank() || !SEGMENT_PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException("Invalid cache key " + field + ": " + value);
        }
        return value;
    }
}
