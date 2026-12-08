package com.cu.sso.user.directory;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cu.sso.user.directory.internal.DefaultOrganizationManagement;
import com.cu.sso.user.directory.internal.DefaultPasswordCredentialManager;
import com.cu.sso.user.directory.internal.DefaultUserDirectory;
import com.cu.sso.user.directory.internal.DefaultUserManagement;
import com.cu.sso.user.directory.internal.MybatisPasswordCredentialStore;
import com.cu.sso.user.directory.internal.MybatisUdUserRepository;
import com.cu.sso.user.directory.internal.UserDirectorySchemaInitializer;
import com.cu.sso.user.directory.internal.UserDirectorySeeder;
import com.cu.sso.user.directory.internal.mapper.UdDeptMapper;
import com.cu.sso.user.directory.internal.mapper.UdUserCredentialMapper;
import com.cu.sso.user.directory.internal.mapper.UdUserDeptMapper;
import com.cu.sso.user.directory.internal.mapper.UdUserMapper;
import org.mybatis.spring.annotation.MapperScan;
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
@AutoConfiguration(
        afterName = {
                "org.springframework.boot.jdbc.autoconfigure.JdbcClientAutoConfiguration",
                "com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration"
        })
@ConditionalOnClass({JdbcClient.class, BaseMapper.class})
@MapperScan("com.cu.sso.user.directory.internal.mapper")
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
    public UserDirectory userDirectory(UdUserMapper udUserMapper) {
        return new DefaultUserDirectory(new MybatisUdUserRepository(udUserMapper));
    }

    @Bean
    public PasswordCredentialStore passwordCredentialStore(UdUserCredentialMapper credentialMapper) {
        return new MybatisPasswordCredentialStore(credentialMapper);
    }

    /** 默认使用 Spring Security 的委托密码编码器（bcrypt 前缀格式），宿主可覆盖。 */
    @Bean
    @ConditionalOnMissingBean(PasswordEncoder.class)
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    public PasswordCredentialManager passwordCredentialManager(UdUserMapper userMapper,
                                                               UdUserCredentialMapper credentialMapper,
                                                               PasswordEncoder passwordEncoder) {
        return new DefaultPasswordCredentialManager(credentialMapper, userMapper, passwordEncoder);
    }

    @Bean
    public UserManagement userManagement(UdUserMapper userMapper,
                                         UdUserCredentialMapper credentialMapper,
                                         UdDeptMapper deptMapper,
                                         UdUserDeptMapper userDeptMapper,
                                         PasswordCredentialManager credentialManager,
                                         PlatformTransactionManager transactionManager) {
        return new DefaultUserManagement(userMapper, credentialMapper, deptMapper, userDeptMapper,
                credentialManager, transactionManager);
    }

    @Bean
    public OrganizationManagement organizationManagement(UdDeptMapper deptMapper,
                                                         UdUserDeptMapper userDeptMapper,
                                                         PlatformTransactionManager transactionManager) {
        return new DefaultOrganizationManagement(deptMapper, userDeptMapper, transactionManager);
    }
}
