package com.cu.sso.server.notification.config;

import com.cu.sso.notification.core.DefaultNotificationPluginRegistry;
import com.cu.sso.notification.core.NotificationPlugin;
import com.cu.sso.notification.core.NotificationPluginRegistry;
import com.cu.sso.notification.core.host.NotificationPluginBootstrap;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 通知插件注册表装配：注册表实现已下沉到契约模块，宿主只负责把容器内的
 * NotificationPlugin Bean 收集起来交给它。
 *
 * @author kewen
 * @since 2026-12-07
 */
@Configuration
public class NotificationPluginRegistryConfig {

    /**
     * Spring 注入全部 NotificationPlugin Bean，按 notificationPluginId 建立索引。
     *
     * @param plugins 已装配的通知插件
     * @return 通知插件注册表
     */
    @Bean
    public NotificationPluginRegistry notificationPluginRegistry(List<NotificationPlugin> plugins) {
        return new DefaultNotificationPluginRegistry(plugins);
    }

    /**
     * 交付给通知插件的运行时上下文；当前 v1 插件无私有状态，保留给未来渠道使用。
     *
     * @param dataSource 宿主数据源
     * @return 通知插件引导上下文
     */
    @Bean
    public NotificationPluginBootstrap notificationPluginBootstrap(DataSource dataSource) {
        return new NotificationPluginBootstrap(dataSource, Map.of());
    }
}
