package com.cu.identityhub.plugin.authentication.core.host;

import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.core.cache.CacheFactory;

import java.util.Map;
import javax.sql.DataSource;

/**
 * 宿主交给插件的运行时引导上下文。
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
 * @since 2026-12-06
 */
public final class PluginBootstrap {

    /** 宿主共享数据源。 */
    private final DataSource dataSource;

    /** 认证轨迹有效期（秒），插件据此对齐自有协议上下文的有效期。 */
    private final int traceTtlSeconds;

    /** 其余宿主参数的只读视图。 */
    private final Map<String, String> settings;

    /** 缓存作用域工厂；未配置时为 null。 */
    private final CacheFactory cacheFactory;

    public PluginBootstrap(DataSource dataSource, int traceTtlSeconds, Map<String, String> settings) {
        this(dataSource, traceTtlSeconds, settings, null);
    }

    public PluginBootstrap(DataSource dataSource, int traceTtlSeconds, Map<String, String> settings,
                           CacheFactory cacheFactory) {
        this.dataSource = dataSource;
        this.traceTtlSeconds = traceTtlSeconds;
        this.settings = settings == null ? Map.of() : Map.copyOf(settings);
        this.cacheFactory = cacheFactory;
    }

    public DataSource dataSource() {
        return dataSource;
    }

    public int traceTtlSeconds() {
        return traceTtlSeconds;
    }

    /**
     * 获取绑定到认证插件命名空间的缓存视图。
     *
     * @param pluginId 认证插件标识
     * @param version 插件数据版本
     * @return scoped cache
     * @throws IllegalStateException 宿主未配置缓存时抛出
     */
    public Cache cacheFor(String pluginId, String version) {
        if (cacheFactory == null) {
            throw new IllegalStateException("Plugin cache is not configured");
        }
        return cacheFactory.scoped("authn-plugin", pluginId, version);
    }

    /** 读取宿主参数；未配置时返回默认值。 */
    public String setting(String key, String defaultValue) {
        String value = settings.get(key);
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
