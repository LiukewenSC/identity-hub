package com.cu.sso.user.directory;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cu.sso.user.directory.internal.DefaultOrganizationManagement;
import com.cu.sso.user.directory.internal.DefaultPasswordCredentialManager;
import com.cu.sso.user.directory.internal.DefaultUserDirectory;
import com.cu.sso.user.directory.internal.DefaultUserManagement;
import com.cu.sso.user.directory.internal.UserDirectorySchemaInitializer;
import com.cu.sso.user.directory.internal.UserDirectorySeeder;
import com.cu.sso.user.directory.internal.repository.OrganizationRepository;
import com.cu.sso.user.directory.internal.repository.PasswordCredentialRepository;
import com.cu.sso.user.directory.internal.repository.UdUserRepository;
import com.cu.sso.user.directory.internal.repository.UserDirectoryPersistenceConfiguration;
import com.cu.sso.user.directory.internal.repository.UserManagementRepository;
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

    @Bean
    public UserDirectorySchemaInitializer userDirectorySchemaInitializer(JdbcClient jdbcClient) {
        return new UserDirectorySchemaInitializer(jdbcClient);
    }

    @Bean
    public UserDirectorySeeder userDirectorySeeder(JdbcClient jdbcClient,
                                                   UserDirectorySchemaInitializer schemaInitializer) {
        return new UserDirectorySeeder(jdbcClient, schemaInitializer);
    }

    @Bean
    public UserDirectory userDirectory(UdUserRepository userRepository) {
        return new DefaultUserDirectory(userRepository);
    }

    /** 默认使用 Spring Security 的委托密码编码器（bcrypt 前缀格式），宿主可覆盖。 */
    @Bean
    @ConditionalOnMissingBean(PasswordEncoder.class)
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    public PasswordCredentialManager passwordCredentialManager(PasswordCredentialRepository credentialRepository,
                                                               PasswordEncoder passwordEncoder) {
        return new DefaultPasswordCredentialManager(credentialRepository, passwordEncoder);
    }

    @Bean
    public UserManagement userManagement(UserManagementRepository userRepository,
                                         OrganizationRepository organizationRepository,
                                         PasswordCredentialManager credentialManager,
                                         PlatformTransactionManager transactionManager) {
        return new DefaultUserManagement(userRepository, organizationRepository,
                credentialManager, transactionManager);
    }

    @Bean
    public OrganizationManagement organizationManagement(OrganizationRepository organizationRepository,
                                                         PlatformTransactionManager transactionManager) {
        return new DefaultOrganizationManagement(organizationRepository, transactionManager);
    }
}
