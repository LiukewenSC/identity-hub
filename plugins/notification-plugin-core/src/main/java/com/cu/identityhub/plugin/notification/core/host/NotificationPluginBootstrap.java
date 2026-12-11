package com.cu.identityhub.plugin.notification.core.host;

import java.util.Map;
import javax.sql.DataSource;

/**
 * 宿主交给通知插件的运行时引导上下文。
 *
 * <p>通知插件通常无私有状态；需要持久化的插件可以经 {@code dataSource()} 访问宿主数据源，
 * 但必须自行建表和解释状态内容，不得依赖宿主领域模型或仓储。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class NotificationPluginBootstrap {

    /** 宿主共享数据源。 */
    private final DataSource dataSource;

    /** 宿主参数的只读视图。 */
    private final Map<String, String> settings;

    /**
     * 构造通知插件引导上下文。
     *
     * @param dataSource 宿主数据源
     * @param settings   宿主参数只读视图
     */
    public NotificationPluginBootstrap(DataSource dataSource, Map<String, String> settings) {
        this.dataSource = dataSource;
        this.settings = settings == null ? Map.of() : Map.copyOf(settings);
    }

    public DataSource dataSource() {
        return dataSource;
    }

    /**
     * 读取宿主参数；未配置时返回默认值。
     *
     * @param key          参数键
     * @param defaultValue 默认值
     * @return 参数值
     */
    public String setting(String key, String defaultValue) {
        String value = settings.get(key);
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
