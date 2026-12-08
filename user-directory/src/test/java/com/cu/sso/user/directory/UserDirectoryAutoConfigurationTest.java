package com.cu.sso.user.directory;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.cu.sso.user.directory.internal.UserDirectorySchemaInitializer;
import com.cu.sso.user.directory.internal.UserDirectorySeeder;
import com.cu.sso.user.directory.internal.mapper.UdUserCredentialMapper;
import com.cu.sso.user.directory.internal.mapper.UdUserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.sqlite.SQLiteDataSource;

import javax.sql.DataSource;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 user-directory 自动装配、建表和种子数据。
 *
 * @author kewen
 * @since 2026-12-06
 */
class UserDirectoryAutoConfigurationTest {

    @TempDir
    Path tempDir;

    @Test
    void createsBeansAndSeedsDemoUsers() {
        Path database = tempDir.resolve("user-directory.db");
        DataSource dataSource = dataSource(database);

        new ApplicationContextRunner()
                .withBean(DataSource.class, () -> dataSource)
                .withBean(JdbcClient.class, () -> JdbcClient.create(dataSource))
                .withBean(PlatformTransactionManager.class, () -> new DataSourceTransactionManager(dataSource))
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
                    assertThat(context).hasSingleBean(UserDirectorySchemaInitializer.class);
                    assertThat(context).hasSingleBean(UserDirectorySeeder.class);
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
                    context.getBean(UserDirectorySeeder.class).seed();
                    assertThat(count(jdbcClient, "ud_user")).isEqualTo(3);
                    assertThat(count(jdbcClient, "ud_dept")).isEqualTo(4);
                });
    }

    private DataSource dataSource(Path database) {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + database.toAbsolutePath());
        return dataSource;
    }

    private int count(JdbcClient jdbcClient, String table) {
        Integer count = jdbcClient.sql("SELECT COUNT(*) FROM " + table).query(Integer.class).single();
        return count == null ? 0 : count;
    }
}
