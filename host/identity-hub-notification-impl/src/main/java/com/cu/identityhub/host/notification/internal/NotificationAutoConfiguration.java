package com.cu.identityhub.host.notification.internal;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.cu.identityhub.host.notification.NotificationInstanceManagementService;
import com.cu.identityhub.host.notification.NotificationSettingService;
import com.cu.identityhub.host.notification.internal.repository.MybatisNotificationPluginInstanceRepository;
import com.cu.identityhub.host.notification.internal.repository.MybatisNotificationSettingRepository;
import com.cu.identityhub.host.notification.internal.repository.NotificationPersistenceConfiguration;
import com.cu.identityhub.host.notification.internal.repository.NotificationPluginInstanceRepository;
import com.cu.identityhub.host.notification.internal.repository.NotificationSettingRepository;
import com.cu.identityhub.host.notification.internal.repository.mybatis.mapper.NotificationPluginInstanceMapper;
import com.cu.identityhub.host.notification.internal.repository.mybatis.mapper.NotificationSettingMapper;
import com.cu.identityhub.host.notification.internal.service.DefaultNotificationInstanceManagementService;
import com.cu.identityhub.host.notification.internal.service.DefaultNotificationInstanceResolver;
import com.cu.identityhub.host.notification.internal.service.DefaultNotificationService;
import com.cu.identityhub.host.notification.internal.service.DefaultNotificationSettingService;
import com.cu.identityhub.host.notification.service.NotificationInstanceResolver;
import com.cu.identityhub.host.notification.service.NotificationService;
import com.cu.identityhub.plugin.notification.core.NotificationPluginRegistry;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 通知域自动装配：实例/设置仓储、管理与设置服务、发送编排与启用实例解析。
 *
 * @author kewen
 * @since 2026-12-11
 */
@AutoConfiguration
@Import(NotificationPersistenceConfiguration.class)
public class NotificationAutoConfiguration {

    /**
     * 创建通知源实例仓储。
     *
     * @param mapper 实例 Mapper
     * @return 仓储实现
     */
    @Bean
    @ConditionalOnMissingBean(NotificationPluginInstanceRepository.class)
    public NotificationPluginInstanceRepository notificationPluginInstanceRepository(
            NotificationPluginInstanceMapper mapper) {
        return new MybatisNotificationPluginInstanceRepository(mapper);
    }

    /**
     * 创建通知设置仓储。
     *
     * @param mapper              设置 Mapper
     * @param identifierGenerator 宿主共享雪花主键生成器
     * @return 仓储实现
     */
    @Bean
    @ConditionalOnMissingBean(NotificationSettingRepository.class)
    public NotificationSettingRepository notificationSettingRepository(NotificationSettingMapper mapper,
                                                                       IdentifierGenerator identifierGenerator) {
        return new MybatisNotificationSettingRepository(mapper, identifierGenerator);
    }

    /**
     * 创建通知源实例管理服务。
     *
     * @param repository 通知源实例仓储
     * @return 管理服务
     */
    @Bean
    @ConditionalOnMissingBean(NotificationInstanceManagementService.class)
    public NotificationInstanceManagementService notificationInstanceManagementService(
            NotificationPluginInstanceRepository repository) {
        return new DefaultNotificationInstanceManagementService(repository);
    }

    /**
     * 创建通知全局设置服务。
     *
     * @param settingRepository  通知设置仓储
     * @param instanceRepository 通知源实例仓储
     * @param pluginRegistry     通知插件注册表
     * @return 设置服务
     */
    @Bean
    @ConditionalOnMissingBean(NotificationSettingService.class)
    public NotificationSettingService notificationSettingService(NotificationSettingRepository settingRepository,
                                                               NotificationPluginInstanceRepository instanceRepository,
                                                               NotificationPluginRegistry pluginRegistry) {
        return new DefaultNotificationSettingService(settingRepository, instanceRepository, pluginRegistry);
    }

    /**
     * 创建通知发送服务。
     *
     * @param pluginRegistry     通知插件注册表
     * @param instanceRepository 通知源实例仓储
     * @param settingRepository  通知设置仓储
     * @param transactionManager 事务管理器
     * @return 发送服务
     */
    @Bean
    @ConditionalOnMissingBean(NotificationService.class)
    public NotificationService notificationService(NotificationPluginRegistry pluginRegistry,
                                                   NotificationPluginInstanceRepository instanceRepository,
                                                   NotificationSettingRepository settingRepository,
                                                   PlatformTransactionManager transactionManager) {
        return new DefaultNotificationService(pluginRegistry, instanceRepository, settingRepository, transactionManager);
    }

    /**
     * 创建启用实例解析器。
     *
     * @param repository 通知源实例仓储
     * @return 解析器
     */
    @Bean
    @ConditionalOnMissingBean(NotificationInstanceResolver.class)
    public NotificationInstanceResolver notificationInstanceResolver(NotificationPluginInstanceRepository repository) {
        return new DefaultNotificationInstanceResolver(repository);
    }
}
