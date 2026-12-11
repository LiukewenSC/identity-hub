package com.cu.identityhub.host.application.internal;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.cu.identityhub.host.application.ApplicationInstanceManagementService;
import com.cu.identityhub.host.application.ApplicationInstanceQueryService;
import com.cu.identityhub.host.application.internal.registry.RepositoryApplicationRegistry;
import com.cu.identityhub.host.application.internal.repository.ApplicationPersistenceConfiguration;
import com.cu.identityhub.host.application.internal.repository.ApplicationPluginInstanceRepository;
import com.cu.identityhub.host.application.internal.repository.MybatisApplicationPluginInstanceRepository;
import com.cu.identityhub.host.application.internal.repository.MybatisPluginStateRepository;
import com.cu.identityhub.host.application.internal.repository.PluginStateRepository;
import com.cu.identityhub.host.application.internal.service.DefaultApplicationInstanceManagementService;
import com.cu.identityhub.host.application.internal.service.DefaultApplicationInstanceQueryService;
import com.cu.identityhub.host.application.internal.state.MybatisApplicationPluginStateService;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.plugin.application.core.host.ApplicationPluginStateService;
import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * 应用实例自动装配：仓储实现、管理/查询服务、应用注册表适配与插件状态服务。
 * 雪花标识生成器由宿主装配统一提供 Bean，本模块不重复注册。
 *
 * @author kewen
 * @since 2026-12-11
 */
@AutoConfiguration
@Import(ApplicationPersistenceConfiguration.class)
public class ApplicationInstanceAutoConfiguration {

    /**
     * 创建应用实例仓储。
     *
     * @return 仓储实现
     */
    @Bean
    @ConditionalOnMissingBean(ApplicationPluginInstanceRepository.class)
    public ApplicationPluginInstanceRepository applicationPluginInstanceRepository(
            com.cu.identityhub.host.application.internal.repository.mybatis.mapper.ApplicationPluginInstanceMapper mapper) {
        return new MybatisApplicationPluginInstanceRepository(mapper);
    }

    /**
     * 创建插件状态仓储。
     *
     * @param mapper            插件状态 Mapper
     * @param identifierGenerator 宿主统一提供的雪花标识生成器
     * @return 仓储实现
     */
    @Bean
    @ConditionalOnMissingBean(PluginStateRepository.class)
    public PluginStateRepository pluginStateRepository(
            com.cu.identityhub.host.application.internal.repository.mybatis.mapper.PluginStateMapper mapper,
            IdentifierGenerator identifierGenerator) {
        return new MybatisPluginStateRepository(mapper, identifierGenerator);
    }

    /**
     * 创建应用实例管理服务。
     *
     * @param repository              应用实例仓储
     * @param permissionSystemService 权限系统服务
     * @return 管理服务
     */
    @Bean
    @ConditionalOnMissingBean(ApplicationInstanceManagementService.class)
    public ApplicationInstanceManagementService applicationInstanceManagementService(
            ApplicationPluginInstanceRepository repository, PermissionSystemService permissionSystemService) {
        return new DefaultApplicationInstanceManagementService(repository, permissionSystemService);
    }

    /**
     * 创建应用实例查询服务。
     *
     * @param repository 应用实例仓储
     * @return 查询服务
     */
    @Bean
    @ConditionalOnMissingBean(ApplicationInstanceQueryService.class)
    public ApplicationInstanceQueryService applicationInstanceQueryService(
            ApplicationPluginInstanceRepository repository) {
        return new DefaultApplicationInstanceQueryService(repository);
    }

    /**
     * 创建通用应用注册表适配器（插件 SPI）。
     *
     * @param repository 应用实例仓储
     * @return 注册表适配器
     */
    @Bean
    @ConditionalOnMissingBean(ApplicationRegistry.class)
    public ApplicationRegistry applicationRegistry(ApplicationPluginInstanceRepository repository) {
        return new RepositoryApplicationRegistry(repository);
    }

    /**
     * 创建插件状态服务（插件 SPI）。
     *
     * @param repository 插件状态仓储
     * @return 状态服务
     */
    @Bean
    @ConditionalOnMissingBean(ApplicationPluginStateService.class)
    public ApplicationPluginStateService applicationPluginStateService(PluginStateRepository repository) {
        return new MybatisApplicationPluginStateService(repository);
    }
}
