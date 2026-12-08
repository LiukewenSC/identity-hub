package com.cu.sso.application.core.host;

import com.cu.sso.core.cache.Cache;
import com.cu.sso.core.cache.CacheFactory;

import java.util.Map;
import javax.sql.DataSource;

/**
 * 宿主交给应用插件的运行时引导上下文。
 *
 * <p>短期流程状态通过 {@link #cacheFor(String, String)} 访问宿主提供的 scoped cache；
 * 持久密钥等数据仍可通过 {@link #dataSource()} 读取，并必须遵守：</p>
 * <ul>
 *   <li>不得自建数据库连接池；</li>
 *   <li>不得裸调 {@code DataSource.getConnection()}，必须经 {@code JdbcTemplate}
 *       或 {@code DataSourceUtils} 取连接。</li>
 * </ul>
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class ApplicationPluginBootstrap {

    /** 宿主共享数据源。 */
    private final DataSource dataSource;

    /** 宿主参数的只读视图。 */
    private final Map<String, String> settings;

    /** 缓存作用域工厂；未配置时为 null。 */
    private final CacheFactory cacheFactory;

    public ApplicationPluginBootstrap(DataSource dataSource, Map<String, String> settings) {
        this(dataSource, settings, null);
    }

    public ApplicationPluginBootstrap(DataSource dataSource, Map<String, String> settings,
                                      CacheFactory cacheFactory) {
        this.dataSource = dataSource;
        this.settings = settings == null ? Map.of() : Map.copyOf(settings);
        this.cacheFactory = cacheFactory;
    }

    /** 返回宿主共享数据源；插件必须经 JdbcTemplate/DataSourceUtils 使用它。 */
    public DataSource dataSource() {
        return dataSource;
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

    /** 读取宿主参数；未配置时返回默认值。 */
    public String setting(String key, String defaultValue) {
        String value = settings.get(key);
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
