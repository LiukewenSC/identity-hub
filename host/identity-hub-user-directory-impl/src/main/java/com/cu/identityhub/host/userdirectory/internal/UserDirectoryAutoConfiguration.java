package com.cu.identityhub.host.userdirectory.internal;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cu.identityhub.host.userdirectory.OrganizationDirectory;
import com.cu.identityhub.host.userdirectory.OrganizationManagement;
import com.cu.identityhub.host.userdirectory.PasswordCredentialManager;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserManagement;
import com.cu.identityhub.host.userdirectory.internal.DefaultOrganizationDirectory;
import com.cu.identityhub.host.userdirectory.internal.DefaultOrganizationManagement;
import com.cu.identityhub.host.userdirectory.internal.DefaultPasswordCredentialManager;
import com.cu.identityhub.host.userdirectory.internal.DefaultUserDirectory;
import com.cu.identityhub.host.userdirectory.internal.DefaultUserManagement;
import com.cu.identityhub.host.userdirectory.internal.repository.OrganizationRepository;
import com.cu.identityhub.host.userdirectory.internal.repository.PasswordCredentialRepository;
import com.cu.identityhub.host.userdirectory.internal.repository.UdUserRepository;
import com.cu.identityhub.host.userdirectory.internal.repository.UserDirectoryPersistenceConfiguration;
import com.cu.identityhub.host.userdirectory.internal.repository.UserManagementRepository;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * user-directory 自动装配：宿主只需依赖本模块即可获得用户目录、密码凭据与管理能力。
 *
 * <p>持久化实现通过 {@link UserDirectoryPersistenceConfiguration} 装配，
 * 本类只依赖仓储接口，不直接接触 MyBatis Mapper 或实体。</p>
 *
 * @author kewen
 * @since 2026-12-06
 */
@AutoConfiguration(
        afterName = {
                "org.springframework.boot.jdbc.autoconfigure.JdbcClientAutoConfiguration",
                "com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration"
        })
@ConditionalOnClass({JdbcClient.class, BaseMapper.class})
@Import(UserDirectoryPersistenceConfiguration.class)
public class UserDirectoryAutoConfiguration {

    /**
     * 创建用户身份目录。
     *
     * @param userRepository 用户账号仓储
     * @return 用户身份目录
     */
    @Bean
    public UserDirectory userDirectory(UdUserRepository userRepository) {
        return new DefaultUserDirectory(userRepository);
    }

    /**
     * 默认使用 Spring Security 的委托密码编码器（bcrypt 前缀格式），宿主可覆盖。
     *
     * @return 密码编码器
     */
    @Bean
    @ConditionalOnMissingBean(PasswordEncoder.class)
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    /**
     * 创建密码凭据管理器。
     *
     * @param credentialRepository 密码凭据仓储
     * @param passwordEncoder      密码编码器
     * @return 密码凭据管理器
     */
    @Bean
    public PasswordCredentialManager passwordCredentialManager(PasswordCredentialRepository credentialRepository,
                                                               PasswordEncoder passwordEncoder) {
        return new DefaultPasswordCredentialManager(credentialRepository, passwordEncoder);
    }

    /**
     * 创建用户管理能力。
     *
     * @param userRepository         用户管理仓储
     * @param organizationRepository 组织机构仓储
     * @param credentialManager      密码凭据管理器
     * @param transactionManager     事务管理器
     * @return 用户管理能力
     */
    @Bean
    public UserManagement userManagement(UserManagementRepository userRepository,
                                         OrganizationRepository organizationRepository,
                                         PasswordCredentialManager credentialManager,
                                         PlatformTransactionManager transactionManager) {
        return new DefaultUserManagement(userRepository, organizationRepository,
                credentialManager, transactionManager);
    }

    /**
     * 创建组织机构管理能力。
     *
     * @param organizationRepository 组织机构仓储
     * @param transactionManager     事务管理器
     * @return 组织机构管理能力
     */
    @Bean
    public OrganizationManagement organizationManagement(OrganizationRepository organizationRepository,
                                                         PlatformTransactionManager transactionManager) {
        return new DefaultOrganizationManagement(organizationRepository, transactionManager);
    }

    /**
     * 创建组织机构只读目录，供授权主体解析使用。
     *
     * @param organizationRepository 组织机构仓储
     * @return 组织机构只读目录
     */
    @Bean
    public OrganizationDirectory organizationDirectory(OrganizationRepository organizationRepository) {
        return new DefaultOrganizationDirectory(organizationRepository);
    }
}
