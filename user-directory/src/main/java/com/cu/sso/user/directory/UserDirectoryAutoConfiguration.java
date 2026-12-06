package com.cu.sso.user.directory;

import com.cu.sso.user.directory.internal.JdbcPasswordCredentialStore;
import com.cu.sso.user.directory.internal.JdbcUserDirectory;
import com.cu.sso.user.directory.internal.UserDirectorySchemaInitializer;
import com.cu.sso.user.directory.internal.UserDirectorySeeder;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.jdbc.JdbcClientAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * user-directory 自动装配：宿主只需依赖本模块即可获得用户目录与密码凭据读取能力。
 *
 * @author kewen
 * @since 2026-12-06
 */
@AutoConfiguration(after = JdbcClientAutoConfiguration.class)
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
}
