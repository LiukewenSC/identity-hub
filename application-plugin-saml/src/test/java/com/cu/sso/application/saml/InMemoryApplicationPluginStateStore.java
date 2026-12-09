package com.cu.sso.application.saml;

import com.cu.sso.application.core.host.ApplicationPluginStateStore;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 测试用内存插件状态存储：模拟宿主按 pluginId + scope + stateKey 隔离的原子写入。
 *
 * @author kewen
 * @since 2026-12-09
 */
final class InMemoryApplicationPluginStateStore implements ApplicationPluginStateStore {

    /** 内存状态表。 */
    private final ConcurrentHashMap<String, String> values = new ConcurrentHashMap<>();

    @Override
    public Optional<String> get(String pluginId, String scope, String stateKey) {
        return Optional.ofNullable(values.get(key(pluginId, scope, stateKey)));
    }

    @Override
    public void put(String pluginId, String scope, String stateKey, String value) {
        values.put(key(pluginId, scope, stateKey), value);
    }

    @Override
    public boolean putIfAbsent(String pluginId, String scope, String stateKey, String value) {
        return values.putIfAbsent(key(pluginId, scope, stateKey), value) == null;
    }

    private String key(String pluginId, String scope, String stateKey) {
        return pluginId + '\u0000' + scope + '\u0000' + stateKey;
    }
}
