package com.cu.identityhub.host.application.internal.repository;

import java.util.Optional;

/**
 * 插件持久状态仓储：按插件标识、作用域和状态键读写不透明状态值。
 *
 * @author kewen
 * @since 2026-12-09
 */
public interface PluginStateRepository {

    /**
     * 读取状态值。
     *
     * @param pluginId 插件标识
     * @param scope 作用域
     * @param stateKey 状态键
     * @return 状态值；不存在时返回空
     */
    Optional<String> findValue(String pluginId, String scope, String stateKey);

    /**
     * 写入或替换状态值。
     *
     * @param pluginId 插件标识
     * @param scope 作用域
     * @param stateKey 状态键
     * @param value 不透明状态值
     */
    void upsert(String pluginId, String scope, String stateKey, String value);

    /**
     * 仅当状态键不存在时写入。
     *
     * @param pluginId 插件标识
     * @param scope 作用域
     * @param stateKey 状态键
     * @param value 不透明状态值
     * @return 写入成功返回 true；已存在返回 false
     */
    boolean insertIfAbsent(String pluginId, String scope, String stateKey, String value);

    /**
     * 仅当当前状态值与期望值一致时替换。
     *
     * @param pluginId 插件标识
     * @param scope 作用域
     * @param stateKey 状态键
     * @param expectedValue 期望的当前值
     * @param newValue 新状态值
     * @return 替换成功返回 true；当前值不一致返回 false
     */
    boolean compareAndSet(String pluginId, String scope, String stateKey,
                          String expectedValue, String newValue);
}
