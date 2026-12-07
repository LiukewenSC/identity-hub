package com.cu.sso.user.directory.internal;

import com.cu.sso.user.directory.PasswordCredential;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证演示用户建表、幂等播种与预计算 BCrypt 哈希。
 *
 * @author kewen
 * @since 2026-12-06
 */
class UserDirectorySeederTest {

    @TempDir
    Path tempDir;

    @Test
    void seedsDemoUsersIdempotentlyWithUsablePasswordHashes() throws Exception {
        JdbcClient jdbcClient = jdbcClient();
        UserDirectorySchemaInitializer schemaInitializer = new UserDirectorySchemaInitializer(jdbcClient);
        UserDirectorySeeder seeder = new UserDirectorySeeder(jdbcClient, schemaInitializer);

        schemaInitializer.initialize();
        seeder.seed();
        seeder.seed();

        assertThat(countAccounts(jdbcClient)).isEqualTo(3);

        JdbcPasswordCredentialStore credentialStore = new JdbcPasswordCredentialStore(jdbcClient);
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

        PasswordCredential admin = credentialStore.findByUserUuid("usr_admin_001").orElseThrow();
        assertThat(admin.getUserUuid()).isEqualTo("usr_admin_001");
        assertThat(encoder.matches("admin123", admin.getPasswordHash())).isTrue();

        PasswordCredential user1 = credentialStore.findByUserUuid("usr_user1_001").orElseThrow();
        assertThat(encoder.matches("password1", user1.getPasswordHash())).isTrue();

        PasswordCredential kewen = credentialStore.findByUserUuid("usr_kewen_001").orElseThrow();
        assertThat(encoder.matches("kewen123", kewen.getPasswordHash())).isTrue();
        assertThat(jdbcClient.sql("SELECT email FROM ud_account WHERE username = 'kewen'")
                .query(String.class).single()).isEqualTo("kewen@example.com");
    }

    private JdbcClient jdbcClient() throws Exception {
        Path database = Files.createTempFile(tempDir, "ud-seed", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        return JdbcClient.create(dataSource);
    }

    private int countAccounts(JdbcClient jdbcClient) {
        Integer count = jdbcClient.sql("SELECT COUNT(*) FROM ud_account").query(Integer.class).single();
        return count == null ? 0 : count;
    }
}
