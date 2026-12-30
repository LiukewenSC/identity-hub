package com.cu.identityhub.host.permission;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cu.identityhub.host.application.ApplicationAccessReferenceService;
import com.cu.identityhub.host.dictionary.DictionaryValueService;
import com.cu.identityhub.host.permission.internal.DefaultFunctionService;
import com.cu.identityhub.host.permission.internal.DefaultGrantService;
import com.cu.identityhub.host.permission.internal.DefaultMenuService;
import com.cu.identityhub.host.permission.internal.DefaultPermissionEvaluationService;
import com.cu.identityhub.host.permission.internal.DefaultPermissionSystemService;
import com.cu.identityhub.host.permission.internal.DefaultRoleService;
import com.cu.identityhub.host.permission.internal.repository.AuthzRepository;
import com.cu.identityhub.host.permission.internal.repository.PermissionPersistenceConfiguration;
import com.cu.identityhub.host.userdirectory.OrganizationDirectory;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * permission-system 自动装配：宿主依赖本模块即可获得权限系统、角色、功能、授权、菜单和判定能力。
 *
 * @author kewen
 * @since 2026-12-10
 */
@AutoConfiguration(
        afterName = {
                "com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration",
                "com.cu.identityhub.host.userdirectory.internal.UserDirectoryAutoConfiguration",
                "org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration"
        })
@ConditionalOnClass({BaseMapper.class, UserDirectory.class, OrganizationDirectory.class})
@Import(PermissionPersistenceConfiguration.class)
public class PermissionSystemAutoConfiguration {

    /**
     * 创建权限系统管理能力。
     *
     * @param repository 授权仓储
     * @return 权限系统管理能力
     */
    @Bean
    @ConditionalOnMissingBean(PermissionSystemService.class)
    public PermissionSystemService permissionSystemService(AuthzRepository repository) {
        return new DefaultPermissionSystemService(repository);
    }

    /**
     * 创建角色管理能力。
     *
     * @param repository            授权仓储
     * @param userDirectory         用户目录
     * @param accessReferenceService 应用准入引用查询
     * @param dictionaryValueService 数据字典值服务（ROLE 类型扩展值）
     * @return 角色管理能力
     */
    @Bean
    @ConditionalOnMissingBean(RoleService.class)
    public RoleService roleService(AuthzRepository repository, UserDirectory userDirectory,
                                   ApplicationAccessReferenceService accessReferenceService,
                                   DictionaryValueService dictionaryValueService) {
        return new DefaultRoleService(repository, userDirectory, accessReferenceService, dictionaryValueService);
    }

    /**
     * 创建功能管理能力。
     *
     * @param repository 授权仓储
     * @param codec      操作目录编解码器
     * @return 功能管理能力
     */
    @Bean
    @ConditionalOnMissingBean(FunctionService.class)
    public FunctionService functionService(AuthzRepository repository, OperationCatalogCodec codec) {
        return new DefaultFunctionService(repository, codec);
    }

    /**
     * 创建功能授权管理能力。
     *
     * @param repository            授权仓储
     * @param userDirectory         用户目录
     * @param organizationDirectory 组织机构只读目录
     * @param codec                 操作目录编解码器
     * @return 功能授权管理能力
     */
    @Bean
    @ConditionalOnMissingBean(GrantService.class)
    public GrantService grantService(AuthzRepository repository,
                                           UserDirectory userDirectory,
                                           OrganizationDirectory organizationDirectory,
                                           OperationCatalogCodec codec) {
        return new DefaultGrantService(repository, userDirectory, organizationDirectory, codec);
    }

    /**
     * 创建菜单管理能力。
     *
     * @param repository 授权仓储
     * @param codec      操作目录编解码器
     * @return 菜单管理能力
     */
    @Bean
    @ConditionalOnMissingBean(MenuService.class)
    public MenuService menuService(AuthzRepository repository, OperationCatalogCodec codec) {
        return new DefaultMenuService(repository, codec);
    }

    /**
     * 创建授权判定能力。
     *
     * @param repository            授权仓储
     * @param userDirectory         用户目录
     * @param organizationDirectory 组织机构只读目录
     * @param codec                 操作目录编解码器
     * @return 授权判定能力
     */
    @Bean
    @ConditionalOnMissingBean(PermissionEvaluationService.class)
    public PermissionEvaluationService permissionEvaluationService(AuthzRepository repository,
                                                     UserDirectory userDirectory,
                                                     OrganizationDirectory organizationDirectory,
                                                     OperationCatalogCodec codec) {
        return new DefaultPermissionEvaluationService(repository, userDirectory, organizationDirectory, codec);
    }
}
