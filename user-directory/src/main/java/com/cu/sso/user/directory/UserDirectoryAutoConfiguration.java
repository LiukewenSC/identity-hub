package com.cu.sso.user.directory;

import com.cu.sso.user.directory.internal.JdbcOrganizationManagement;
import com.cu.sso.user.directory.internal.JdbcPasswordCredentialManager;
import com.cu.sso.user.directory.internal.JdbcPasswordCredentialStore;
import com.cu.sso.user.directory.internal.JdbcUserDirectory;
import com.cu.sso.user.directory.internal.JdbcUserManagement;
import com.cu.sso.user.directory.internal.UserDirectorySchemaInitializer;
import com.cu.sso.user.directory.internal.UserDirectorySeeder;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * user-directory 自动装配：宿主只需依赖本模块即可获得用户目录、密码凭据与管理能力。
 *
 * @author kewen
 * @since 2026-12-06
 */
@AutoConfiguration(afterName = "org.springframework.boot.jdbc.autoconfigure.JdbcClientAutoConfiguration")
@ConditionalOnClass(JdbcClient.class)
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
    public UserDirectory userDirectory(JdbcClient jdbcClient) {
        return new JdbcUserDirectory(jdbcClient);
    }

    @Bean
    public PasswordCredentialStore passwordCredentialStore(JdbcClient jdbcClient) {
        return new JdbcPasswordCredentialStore(jdbcClient);
    }

    /** 默认使用 Spring Security 的委托密码编码器（bcrypt 前缀格式），宿主可覆盖。 */
    @Bean
    @ConditionalOnMissingBean(PasswordEncoder.class)
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    public PasswordCredentialManager passwordCredentialManager(JdbcClient jdbcClient,
                                                               PasswordEncoder passwordEncoder) {
        return new JdbcPasswordCredentialManager(jdbcClient, passwordEncoder);
    }

    @Bean
    public UserManagement userManagement(JdbcClient jdbcClient,
                                         PasswordCredentialManager credentialManager,
                                         PlatformTransactionManager transactionManager) {
        return new JdbcUserManagement(jdbcClient, credentialManager, transactionManager);
    }

    @Bean
    public OrganizationManagement organizationManagement(JdbcClient jdbcClient,
                                                         PlatformTransactionManager transactionManager) {
        return new JdbcOrganizationManagement(jdbcClient, transactionManager);
    }
}
