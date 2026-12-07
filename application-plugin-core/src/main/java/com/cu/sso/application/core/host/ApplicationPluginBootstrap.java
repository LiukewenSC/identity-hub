package com.cu.sso.application.core.host;

import java.util.Map;
import javax.sql.DataSource;

/**
 * 宿主交给应用插件的运行时引导上下文。
 *
 * <p>插件通过 {@code dataSource()} 访问宿主数据源，并必须满足两条约束：</p>
 * <ul>
 *   <li>不得自建数据库连接池；</li>
 *   <li>不得裸调 {@code DataSource.getConnection()}，必须经 {@code JdbcTemplate}
 *       或 {@code DataSourceUtils} 取连接。</li>
 * </ul>
 * 原因是宿主把登录完成时的插件写入包在自己的事务边界内；绕过这些取连接方式
 * 会让插件的私有状态写入脱离宿主事务，出现"授权码已写入但登录态未完成"。
 * 插件对事务本身无需感知。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class ApplicationPluginBootstrap {

    /** 宿主共享数据源。 */
    private final DataSource dataSource;

    /** 宿主参数的只读视图。 */
    private final Map<String, String> settings;

    public ApplicationPluginBootstrap(DataSource dataSource, Map<String, String> settings) {
        this.dataSource = dataSource;
        this.settings = settings == null ? Map.of() : Map.copyOf(settings);
    }

    /** 返回宿主共享数据源；插件必须经 JdbcTemplate/DataSourceUtils 使用它。 */
    public DataSource dataSource() {
        return dataSource;
    }

    /** 读取宿主参数；未配置时返回默认值。 */
    public String setting(String key, String defaultValue) {
        String value = settings.get(key);
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
