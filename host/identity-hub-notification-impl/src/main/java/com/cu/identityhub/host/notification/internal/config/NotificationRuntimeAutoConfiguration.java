package com.cu.identityhub.host.notification.internal.config;

import com.cu.identityhub.plugin.notification.core.DefaultNotificationPluginRegistry;
import com.cu.identityhub.plugin.notification.core.NotificationPlugin;
import com.cu.identityhub.plugin.notification.core.NotificationPluginRegistry;
import com.cu.identityhub.plugin.notification.core.host.NotificationPluginBootstrap;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;

/**
 * 通知插件运行时装配：通知插件注册表和插件 bootstrap。
 * 实例仓储与域服务由 {@code NotificationAutoConfiguration} 承载。
 *
 * @author kewen
 * @since 2026-12-10
 */
@AutoConfiguration
public class NotificationRuntimeAutoConfiguration {

    /**
     * 通知插件注册表。
     *
     * @param plugins 当前进程加载的通知插件
     * @return 注册表
     */
    @Bean
    public NotificationPluginRegistry notificationPluginRegistry(List<NotificationPlugin> plugins) {
        return new DefaultNotificationPluginRegistry(plugins);
    }

    /**
     * 通知插件引导上下文。
     *
     * @param dataSource 宿主共享数据源
     * @return 引导上下文
     */
    @Bean
    public NotificationPluginBootstrap notificationPluginBootstrap(DataSource dataSource) {
        return new NotificationPluginBootstrap(dataSource, Map.of());
    }
}
