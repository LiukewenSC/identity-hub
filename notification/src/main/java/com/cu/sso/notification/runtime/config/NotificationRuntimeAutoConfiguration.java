package com.cu.sso.notification.runtime.config;

import com.cu.sso.notification.core.DefaultNotificationPluginRegistry;
import com.cu.sso.notification.core.NotificationPlugin;
import com.cu.sso.notification.core.NotificationPluginRegistry;
import com.cu.sso.notification.core.host.NotificationPluginBootstrap;
import com.cu.sso.notification.runtime.repository.MybatisNotificationPluginInstanceRepository;
import com.cu.sso.notification.runtime.repository.NotificationPluginInstanceRepository;
import com.cu.sso.notification.runtime.service.DefaultNotificationInstanceResolver;
import com.cu.sso.notification.runtime.service.NotificationInstanceResolver;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;

/**
 * 通知运行时自动装配：实例仓储、启用实例解析、通知插件注册表和插件 bootstrap。
 *
 * <p>本模块只承载通知源实例解析和插件运行时；默认通知源、系统收件人和测试发送
 * 仍由 sso-server 的 NotificationService 负责。</p>
 *
 * @author kewen
 * @since 2026-12-10
 */
@AutoConfiguration
@MapperScan("com.cu.sso.notification.runtime.repository.mybatis.mapper")
@Import(MybatisNotificationPluginInstanceRepository.class)
public class NotificationRuntimeAutoConfiguration {

    /**
     * 启用实例解析器。
     *
     * @param repository 通知源实例仓储
     * @return 解析器
     */
    @Bean
    public NotificationInstanceResolver notificationInstanceResolver(
            NotificationPluginInstanceRepository repository) {
        return new DefaultNotificationInstanceResolver(repository);
    }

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
