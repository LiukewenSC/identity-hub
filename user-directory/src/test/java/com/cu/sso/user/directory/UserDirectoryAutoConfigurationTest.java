package com.cu.sso.user.directory;

import com.cu.sso.user.directory.internal.UserDirectorySchemaInitializer;
import com.cu.sso.user.directory.internal.UserDirectorySeeder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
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

        new ApplicationContextRunner()
                .withBean(DataSource.class, () -> dataSource(database))
                .withBean(JdbcClient.class, () -> JdbcClient.create(dataSource(database)))
                .withConfiguration(AutoConfigurations.of(UserDirectoryAutoConfiguration.class))
                .run(context -> {
                    assertThat(context).hasSingleBean(UserDirectory.class);
                    assertThat(context).hasSingleBean(PasswordCredentialStore.class);
                    assertThat(context).hasSingleBean(UserDirectorySchemaInitializer.class);
                    assertThat(context).hasSingleBean(UserDirectorySeeder.class);

                    UserDirectory directory = context.getBean(UserDirectory.class);
                    assertThat(directory.findByUsername("admin")).isPresent();
                    assertThat(directory.findByEmail("kewen@example.com")).isPresent();
                    assertThat(directory.findByUsername("missing")).isEmpty();

                    PasswordCredentialStore credentialStore = context.getBean(PasswordCredentialStore.class);
                    assertThat(credentialStore.findByUserUuid("usr_admin_001")).isPresent();
                    assertThat(credentialStore.findByUserUuid("missing")).isEmpty();

                    JdbcClient jdbcClient = context.getBean(JdbcClient.class);
                    assertThat(countAccounts(jdbcClient)).isEqualTo(3);
                    context.getBean(UserDirectorySeeder.class).seed();
                    assertThat(countAccounts(jdbcClient)).isEqualTo(3);
                });
    }

    private DataSource dataSource(Path database) {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + database.toAbsolutePath());
        return dataSource;
    }

    private int countAccounts(JdbcClient jdbcClient) {
        Integer count = jdbcClient.sql("SELECT COUNT(*) FROM ud_account").query(Integer.class).single();
        return count == null ? 0 : count;
    }
}
