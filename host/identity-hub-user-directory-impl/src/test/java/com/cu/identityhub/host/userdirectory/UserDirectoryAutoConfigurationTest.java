package com.cu.identityhub.host.userdirectory;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.test.support.MySqlTestSchema;
import com.cu.identityhub.host.userdirectory.internal.UserDirectoryAutoConfiguration;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserCredentialMapper;
import com.cu.identityhub.host.userdirectory.internal.repository.PasswordCredentialStore;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 user-directory 自动装配以及中央初始化脚本写入的演示数据。
 *
 * @author kewen
 * @since 2026-12-06
 */
class UserDirectoryAutoConfigurationTest {

    private static final SnowflakeIdGenerator ID_GENERATOR = new SnowflakeIdGenerator(1, 1);

    @Test
    void createsBeansAndReadsCentralSeedData() {
        try (MySqlTestSchema schema = MySqlTestSchema.createWithSampleData()) {
            DataSource dataSource = schema.dataSource();

            new ApplicationContextRunner()
                    .withBean(SnowflakeIdGenerator.class, () -> ID_GENERATOR)
                    .withBean(IdentifierGenerator.class, () -> entity -> ID_GENERATOR.nextId())
                    .withBean(DataSource.class, () -> dataSource)
                    .withBean(JdbcClient.class, () -> JdbcClient.create(dataSource))
                    .withBean(PlatformTransactionManager.class, () -> new DataSourceTransactionManager(dataSource))
                    .withBean(com.cu.identityhub.host.file.FileStorageService.class,
                            () -> org.mockito.Mockito.mock(com.cu.identityhub.host.file.FileStorageService.class))
                    .withBean(com.cu.identityhub.host.dictionary.DictionaryValueService.class,
                            () -> com.cu.identityhub.test.support.NoopDictionaryValueService.INSTANCE)
                    .withPropertyValues("mybatis-plus.global-config.banner=false")
                    .withConfiguration(AutoConfigurations.of(
                            MybatisPlusAutoConfiguration.class,
                            UserDirectoryAutoConfiguration.class))
                    .run(context -> {
                        assertThat(context).hasSingleBean(UserDirectory.class);
                        assertThat(context).hasSingleBean(PasswordCredentialStore.class);
                        assertThat(context).hasSingleBean(PasswordEncoder.class);
                        assertThat(context).hasSingleBean(PasswordCredentialManager.class);
                        assertThat(context).hasSingleBean(UserManagement.class);
                        assertThat(context).hasSingleBean(OrganizationManagement.class);
                        assertThat(context).hasSingleBean(UserPolicyService.class);
                        assertThat(context).hasSingleBean(UdUserMapper.class);
                        assertThat(context).hasSingleBean(UdUserCredentialMapper.class);

                        UserDirectory directory = context.getBean(UserDirectory.class);
                        assertThat(directory.findByUsername("admin")).isPresent();
                        assertThat(directory.findByEmployeeNo("E0001")).isPresent();
                        assertThat(directory.findByEmail("kewen@example.com")).isPresent();
                        assertThat(directory.findByUsername("missing")).isEmpty();

                        PasswordCredentialStore credentialStore = context.getBean(PasswordCredentialStore.class);
                        long adminId = directory.findByEmployeeNo("E0001").orElseThrow().getId();
                        assertThat(credentialStore.findByUserId(adminId)).isPresent();
                        assertThat(credentialStore.findByUserId(999L)).isEmpty();

                        JdbcClient jdbcClient = context.getBean(JdbcClient.class);
                        assertThat(count(jdbcClient, "ud_user")).isEqualTo(3);
                        assertThat(count(jdbcClient, "ud_dept")).isEqualTo(4);
                        new ResourceDatabasePopulator(
                                new ClassPathResource("relation/sql/data.sql")).execute(dataSource);
                        assertThat(count(jdbcClient, "ud_user")).isEqualTo(3);
                        assertThat(count(jdbcClient, "ud_dept")).isEqualTo(4);
                    });
        }
    }

    private int count(JdbcClient jdbcClient, String table) {
        Integer count = jdbcClient.sql("SELECT COUNT(*) FROM " + table).query(Integer.class).single();
        return count == null ? 0 : count;
    }
}
