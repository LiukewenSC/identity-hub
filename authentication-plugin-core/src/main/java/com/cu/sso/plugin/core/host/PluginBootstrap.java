package com.cu.sso.plugin.core.host;

import java.util.Map;
import javax.sql.DataSource;

/**
 * 宿主交给插件的运行时引导上下文。
 *
 * <p>插件通过 {@code dataSource()} 访问宿主数据源，并必须满足两条约束：</p>
 * <ul>
 *   <li>不得自建数据库连接池；</li>
 *   <li>不得裸调 {@code DataSource.getConnection()}，必须经 {@code JdbcTemplate}
 *       或 {@code DataSourceUtils} 取连接。</li>
 * </ul>
 * 原因是宿主把一次认证提交包在自己的事务边界内，而事务连接只对这些取连接方式可见；
 * 绕过它们会让插件的私有状态写入脱离宿主事务，出现"状态已消费但轨迹未认证成功"。
 * 插件对事务本身无需感知。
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

    public PluginBootstrap(DataSource dataSource, int traceTtlSeconds, Map<String, String> settings) {
        this.dataSource = dataSource;
        this.traceTtlSeconds = traceTtlSeconds;
        this.settings = settings == null ? Map.of() : Map.copyOf(settings);
    }

    public DataSource dataSource() {
        return dataSource;
    }

    public int traceTtlSeconds() {
        return traceTtlSeconds;
    }

    /** 读取宿主参数；未配置时返回默认值。 */
    public String setting(String key, String defaultValue) {
        String value = settings.get(key);
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
