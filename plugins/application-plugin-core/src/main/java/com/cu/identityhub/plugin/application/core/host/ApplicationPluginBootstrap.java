package com.cu.identityhub.plugin.application.core.host;

import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.core.cache.CacheFactory;

import java.util.Map;

/**
 * 宿主交给应用插件的运行时引导上下文。
 *
 * <p>短期流程状态通过 {@link #cacheFor(String, String)} 访问宿主提供的 scoped cache；
 * 持久状态通过 {@link #stateService()} 读写，插件 MUST NOT 直接访问数据库。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class ApplicationPluginBootstrap {

    /** 宿主参数的只读视图。 */
    private final Map<String, String> settings;

    /** 缓存作用域工厂；未配置时为 null。 */
    private final CacheFactory cacheFactory;

    /** 宿主提供的插件持久状态服务；未配置时为 null。 */
    private final ApplicationPluginStateService stateService;

    public ApplicationPluginBootstrap(Map<String, String> settings,
                                      CacheFactory cacheFactory,
                                      ApplicationPluginStateService stateService) {
        this.settings = settings == null ? Map.of() : Map.copyOf(settings);
        this.cacheFactory = cacheFactory;
        this.stateService = stateService;
    }

    /**
     * 获取绑定到应用插件命名空间的缓存视图。
     *
     * @param pluginId 应用插件标识
     * @param version 插件数据版本
     * @return scoped cache
     * @throws IllegalStateException 宿主未配置缓存时抛出
     */
    public Cache cacheFor(String pluginId, String version) {
        if (cacheFactory == null) {
            throw new IllegalStateException("Plugin cache is not configured");
        }
        return cacheFactory.scoped("app-plugin", pluginId, version);
    }

    /**
     * 返回宿主提供的插件持久状态服务。
     *
     * @return 插件状态服务
     * @throws IllegalStateException 宿主未配置状态服务时抛出
     */
    public ApplicationPluginStateService stateService() {
        if (stateService == null) {
            throw new IllegalStateException("Plugin state service is not configured");
        }
        return stateService;
    }

    /** 读取宿主参数；未配置时返回默认值。 */
    public String setting(String key, String defaultValue) {
        String value = settings.get(key);
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
