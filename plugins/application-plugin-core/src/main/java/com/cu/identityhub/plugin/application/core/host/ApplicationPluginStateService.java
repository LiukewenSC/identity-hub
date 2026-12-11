package com.cu.identityhub.plugin.application.core.host;

import java.util.Optional;

/**
 * 宿主提供给应用插件的持久状态服务：按插件、作用域和状态键隔离，值对宿主保持不透明。
 *
 * <p>插件只能通过该契约持久化状态，MUST NOT 直接访问数据库。当前作用域固定为
 * {@code global}；未来多租户可使用 {@code tenant:<id>}。该服务提供原子 CAS，用于多实例并发更新。</p>
 *
 * @author kewen
 * @since 2026-12-09
 */
public interface ApplicationPluginStateService {

    /**
     * 读取状态值。
     *
     * @param pluginId 插件标识
     * @param scope 作用域，当前为 global
     * @param stateKey 状态键
     * @return 状态值；不存在时返回空
     */
    Optional<String> get(String pluginId, String scope, String stateKey);

    /**
     * 写入或替换状态值。
     *
     * @param pluginId 插件标识
     * @param scope 作用域
     * @param stateKey 状态键
     * @param value 不透明状态值
     */
    void put(String pluginId, String scope, String stateKey, String value);

    /**
     * 仅当状态键不存在时写入。
     *
     * @param pluginId 插件标识
     * @param scope 作用域
     * @param stateKey 状态键
     * @param value 不透明状态值
     * @return 写入成功返回 true；已存在返回 false
     */
    boolean putIfAbsent(String pluginId, String scope, String stateKey, String value);

    /**
     * 仅当当前值与期望值一致时替换状态值，用于多实例并发更新。
     *
     * @param pluginId 插件标识
     * @param scope 作用域
     * @param stateKey 状态键
     * @param expectedValue 期望的当前值
     * @param newValue 新状态值
     * @return 替换成功返回 true；当前值与期望值不一致返回 false
     */
    boolean compareAndSet(String pluginId, String scope, String stateKey,
                          String expectedValue, String newValue);
}
