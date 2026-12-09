package com.cu.sso.application.core.host;

import java.util.Optional;

/**
 * 宿主提供给应用插件的持久状态存储：按插件、作用域和状态键隔离，值对宿主保持不透明。
 *
 * <p>插件只能通过该契约持久化状态，MUST NOT 直接访问数据库。当前作用域固定为
 * {@code global}；未来多租户可使用 {@code tenant:<id>}。</p>
 *
 * @author kewen
 * @since 2026-12-09
 */
public interface ApplicationPluginStateStore {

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
}
