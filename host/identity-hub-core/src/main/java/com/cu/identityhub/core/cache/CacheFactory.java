package com.cu.identityhub.core.cache;

/**
 * 缓存作用域工厂：由宿主绑定租户与全局前缀，为插件创建独立命名空间的缓存视图。
 *
 * @author kewen
 * @since 2026-12-08
 */
public interface CacheFactory {

    /**
     * 创建绑定到指定域/组件/版本的缓存视图。
     *
     * @param domain 逻辑域，例如 authn-plugin、app-plugin
     * @param component 组件或插件标识
     * @param version 数据版本，例如 v1
     * @return 绑定命名空间的缓存
     */
    Cache scoped(String domain, String component, String version);
}
