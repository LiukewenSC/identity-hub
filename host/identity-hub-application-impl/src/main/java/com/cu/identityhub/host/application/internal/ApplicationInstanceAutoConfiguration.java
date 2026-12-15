package com.cu.identityhub.host.application.internal;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.cu.identityhub.host.application.ApplicationAccessDecisionService;
import com.cu.identityhub.host.application.ApplicationAccessGrantService;
import com.cu.identityhub.host.application.ApplicationAccessReferenceService;
import com.cu.identityhub.host.application.ApplicationInstanceManagementService;
import com.cu.identityhub.host.application.ApplicationInstanceQueryService;
import com.cu.identityhub.host.application.internal.registry.RepositoryApplicationRegistry;
import com.cu.identityhub.host.application.internal.repository.ApplicationAccessGrantRepository;
import com.cu.identityhub.host.application.internal.repository.ApplicationPersistenceConfiguration;
import com.cu.identityhub.host.application.internal.repository.ApplicationPluginInstanceRepository;
import com.cu.identityhub.host.application.internal.repository.MybatisApplicationAccessGrantRepository;
import com.cu.identityhub.host.application.internal.repository.MybatisApplicationPluginInstanceRepository;
import com.cu.identityhub.host.application.internal.repository.MybatisPluginStateRepository;
import com.cu.identityhub.host.application.internal.repository.PluginStateRepository;
import com.cu.identityhub.host.application.internal.service.DefaultApplicationAccessDecisionService;
import com.cu.identityhub.host.application.internal.service.DefaultApplicationAccessGrantService;
import com.cu.identityhub.host.application.internal.service.DefaultApplicationAccessReferenceService;
import com.cu.identityhub.host.application.internal.service.DefaultApplicationInstanceManagementService;
import com.cu.identityhub.host.application.internal.service.DefaultApplicationInstanceQueryService;
import com.cu.identityhub.host.application.internal.state.MybatisApplicationPluginStateService;
import com.cu.identityhub.host.permission.PermissionEvaluationService;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.host.permission.RoleService;
import com.cu.identityhub.host.userdirectory.OrganizationDirectory;
import com.cu.identityhub.host.userdirectory.UserDirectory;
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
     * @param accessGrantRepository   准入行仓储
     * @param fileStorageService      文件存储服务（图标文件校验与旧图标回收）
     * @return 管理服务
     */
    @Bean
    @ConditionalOnMissingBean(ApplicationInstanceManagementService.class)
    public ApplicationInstanceManagementService applicationInstanceManagementService(
            ApplicationPluginInstanceRepository repository, PermissionSystemService permissionSystemService,
            ApplicationAccessGrantRepository accessGrantRepository,
            com.cu.identityhub.host.file.FileStorageService fileStorageService) {
        return new DefaultApplicationInstanceManagementService(repository, permissionSystemService,
                accessGrantRepository, fileStorageService);
    }

    /**
     * 创建准入行仓储。
     *
     * @param mapper 准入行 Mapper
     * @return 仓储实现
     */
    @Bean
    @ConditionalOnMissingBean(ApplicationAccessGrantRepository.class)
    public ApplicationAccessGrantRepository applicationAccessGrantRepository(
            com.cu.identityhub.host.application.internal.repository.mybatis.mapper.ApplicationAccessGrantMapper mapper) {
        return new MybatisApplicationAccessGrantRepository(mapper);
    }

    /**
     * 创建准入维护服务。
     *
     * @param instanceRepository      应用实例仓储
     * @param accessGrantRepository   准入行仓储
     * @param userDirectory           用户只读目录
     * @param organizationDirectory   组织机构只读目录
     * @param permissionSystemService 权限系统服务
     * @param roleService             角色服务
     * @return 准入维护服务
     */
    @Bean
    @ConditionalOnMissingBean(ApplicationAccessGrantService.class)
    public ApplicationAccessGrantService applicationAccessGrantService(
            ApplicationPluginInstanceRepository instanceRepository,
            ApplicationAccessGrantRepository accessGrantRepository,
            UserDirectory userDirectory,
            OrganizationDirectory organizationDirectory,
            PermissionSystemService permissionSystemService,
            RoleService roleService) {
        return new DefaultApplicationAccessGrantService(instanceRepository, accessGrantRepository, userDirectory,
                organizationDirectory, permissionSystemService, roleService);
    }

    /**
     * 创建准入角色引用查询服务（独立端口，避免与角色服务互依赖成环）。
     *
     * @param accessGrantRepository   准入行仓储
     * @param permissionSystemService 权限系统服务
     * @return 引用查询服务
     */
    @Bean
    @ConditionalOnMissingBean(ApplicationAccessReferenceService.class)
    public ApplicationAccessReferenceService applicationAccessReferenceService(
            ApplicationAccessGrantRepository accessGrantRepository,
            PermissionSystemService permissionSystemService) {
        return new DefaultApplicationAccessReferenceService(accessGrantRepository, permissionSystemService);
    }

    /**
     * 创建准入判定服务。
     *
     * @param instanceRepository      应用实例仓储
     * @param accessGrantRepository   准入行仓储
     * @param userDirectory           用户只读目录
     * @param organizationDirectory   组织机构只读目录
     * @param evaluationService       权限判定服务
     * @param permissionSystemService 权限系统服务
     * @return 准入判定服务
     */
    @Bean
    @ConditionalOnMissingBean(ApplicationAccessDecisionService.class)
    public ApplicationAccessDecisionService applicationAccessDecisionService(
            ApplicationPluginInstanceRepository instanceRepository,
            ApplicationAccessGrantRepository accessGrantRepository,
            UserDirectory userDirectory,
            OrganizationDirectory organizationDirectory,
            PermissionEvaluationService evaluationService,
            PermissionSystemService permissionSystemService) {
        return new DefaultApplicationAccessDecisionService(instanceRepository, accessGrantRepository, userDirectory,
                organizationDirectory, evaluationService, permissionSystemService);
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
