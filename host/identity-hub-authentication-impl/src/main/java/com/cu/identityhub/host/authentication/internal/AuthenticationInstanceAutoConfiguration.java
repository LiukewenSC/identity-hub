package com.cu.identityhub.host.authentication.internal;

import com.cu.identityhub.host.authentication.AuthenticationSourceManagementService;
import com.cu.identityhub.host.authentication.AuthenticationSourceQueryService;
import com.cu.identityhub.host.authentication.internal.repository.AuthenticationPersistenceConfiguration;
import com.cu.identityhub.host.authentication.internal.repository.AuthenticationPluginInstanceRepository;
import com.cu.identityhub.host.authentication.internal.repository.MybatisAuthenticationPluginInstanceRepository;
import com.cu.identityhub.host.authentication.internal.repository.mybatis.mapper.AuthenticationPluginInstanceMapper;
import com.cu.identityhub.host.authentication.internal.service.DefaultAuthenticationSourceManagementService;
import com.cu.identityhub.host.authentication.internal.service.DefaultAuthenticationSourceQueryService;
import com.cu.identityhub.host.audit.AuditRecorder;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.authentication.internal.service.AuthenticationFailureRecorderAdapter;
import com.cu.identityhub.host.authentication.internal.service.LocalAccountLookupAdapter;
import com.cu.identityhub.host.authentication.internal.service.LocalUserResolver;
import com.cu.identityhub.host.authentication.internal.service.PasswordVerifierAdapter;
import com.cu.identityhub.host.userdirectory.LoginFailureService;
import com.cu.identityhub.host.userdirectory.PasswordCredentialManager;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.plugin.authentication.core.host.AuthenticationFailureRecorder;
import com.cu.identityhub.plugin.authentication.core.host.ExternalIdentityResolver;
import com.cu.identityhub.plugin.authentication.core.host.LocalAccountLookup;
import com.cu.identityhub.plugin.authentication.core.host.PasswordVerifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * 认证源自动装配：实例仓储、管理/查询服务与插件宿主回调适配器。
 *
 * @author kewen
 * @since 2026-12-11
 */
@AutoConfiguration
@Import(AuthenticationPersistenceConfiguration.class)
public class AuthenticationInstanceAutoConfiguration {

    /**
     * 创建认证源实例仓储。
     *
     * @param mapper 实例 Mapper
     * @return 仓储实现
     */
    @Bean
    @ConditionalOnMissingBean(AuthenticationPluginInstanceRepository.class)
    public AuthenticationPluginInstanceRepository authenticationPluginInstanceRepository(
            AuthenticationPluginInstanceMapper mapper) {
        return new MybatisAuthenticationPluginInstanceRepository(mapper);
    }

    /**
     * 创建认证源管理服务。
     *
     * @param repository         认证源实例仓储
     * @param fileStorageService 文件存储服务（图标文件校验与回收）
     * @return 管理服务
     */
    @Bean
    @ConditionalOnMissingBean(AuthenticationSourceManagementService.class)
    public AuthenticationSourceManagementService authenticationSourceManagementService(
            AuthenticationPluginInstanceRepository repository, FileStorageService fileStorageService) {
        return new DefaultAuthenticationSourceManagementService(repository, fileStorageService);
    }

    /**
     * 创建认证源查询服务。
     *
     * @param repository 认证源实例仓储
     * @return 查询服务
     */
    @Bean
    @ConditionalOnMissingBean(AuthenticationSourceQueryService.class)
    public AuthenticationSourceQueryService authenticationSourceQueryService(
            AuthenticationPluginInstanceRepository repository) {
        return new DefaultAuthenticationSourceQueryService(repository);
    }

    /**
     * 创建外部主体解析器（插件 SPI 回调）。
     *
     * @param userDirectory 用户身份目录
     * @param repository    认证源实例仓储
     * @return 解析器
     */
    @Bean
    @ConditionalOnMissingBean(ExternalIdentityResolver.class)
    public ExternalIdentityResolver externalIdentityResolver(UserDirectory userDirectory,
                                                             AuthenticationPluginInstanceRepository repository) {
        return new LocalUserResolver(userDirectory, repository);
    }

    /**
     * 创建本地账号查找回调适配器（插件 SPI 回调）。
     *
     * @param userDirectory       用户身份目录
     * @param loginFailureService 登录失败服务（临时锁定标记）
     * @return 查找适配器
     */
    @Bean
    @ConditionalOnMissingBean(LocalAccountLookup.class)
    public LocalAccountLookup localAccountLookup(UserDirectory userDirectory,
                                                  LoginFailureService loginFailureService) {
        return new LocalAccountLookupAdapter(userDirectory, loginFailureService);
    }

    /**
     * 创建登录失败上报回调适配器（插件 SPI 回调）。
     *
     * @param loginFailureService 登录失败服务
     * @param auditRecorder       审计记录入口，裁剪装配下可为空
     * @return 失败上报适配器
     */
    @Bean
    @ConditionalOnMissingBean(AuthenticationFailureRecorder.class)
    public AuthenticationFailureRecorder authenticationFailureRecorder(
            LoginFailureService loginFailureService,
            org.springframework.beans.factory.ObjectProvider<AuditRecorder> auditRecorder) {
        return new AuthenticationFailureRecorderAdapter(loginFailureService, auditRecorder.getIfAvailable());
    }

    /**
     * 创建口令校验回调适配器（插件 SPI 回调）。
     *
     * @param passwordCredentialManager 密码凭据管理器
     * @return 校验适配器
     */
    @Bean
    @ConditionalOnMissingBean(PasswordVerifier.class)
    public PasswordVerifier passwordVerifier(PasswordCredentialManager passwordCredentialManager) {
        return new PasswordVerifierAdapter(passwordCredentialManager);
    }
}
