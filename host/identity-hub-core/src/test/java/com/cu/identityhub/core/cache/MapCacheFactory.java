package com.cu.identityhub.core.cache;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 测试用缓存作用域工厂：每个 domain/component/version 一个 MapCache。
 *
 * @author kewen
 * @since 2026-12-08
 */
public class MapCacheFactory implements CacheFactory {

    private final ConcurrentHashMap<String, Cache> caches = new ConcurrentHashMap<>();

    @Override
    public Cache scoped(String domain, String component, String version) {
        return caches.computeIfAbsent(domain + ":" + component + ":" + version, ignored -> new MapCache());
    }
}
