package com.cu.sso.user.directory.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证密码凭据写入、启用状态切换和用户存在性校验。
 *
 * @author kewen
 * @since 2026-12-08
 */
class JdbcPasswordCredentialManagerTest {

    @TempDir
    Path tempDir;

    @Test
    void hashesPasswordAndKeepsCredentialEnabledState() throws Exception {
        JdbcClient jdbcClient = jdbcClient();
        new UserDirectorySchemaInitializer(jdbcClient).initialize();
        long userId = insertUser(jdbcClient, "E0001", "admin");

        PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        JdbcPasswordCredentialManager manager = new JdbcPasswordCredentialManager(jdbcClient, encoder);

        manager.setPassword(userId, "admin123");
        JdbcPasswordCredentialStore store = new JdbcPasswordCredentialStore(jdbcClient);
        assertThat(encoder.matches("admin123", store.findByUserId(userId).orElseThrow().getPasswordHash()))
                .isTrue();
        assertThat(store.findByUserId(userId).orElseThrow().isEnabled()).isTrue();

        manager.setEnabled(userId, false);
        assertThat(store.findByUserId(userId).orElseThrow().isEnabled()).isFalse();

        manager.setPassword(userId, "new-password");
        assertThat(store.findByUserId(userId).orElseThrow().isEnabled()).isFalse();
        assertThat(encoder.matches("new-password", store.findByUserId(userId).orElseThrow().getPasswordHash()))
                .isTrue();
    }

    @Test
    void createsCredentialRowWhenTogglingEnabled() throws Exception {
        JdbcClient jdbcClient = jdbcClient();
        new UserDirectorySchemaInitializer(jdbcClient).initialize();
        long userId = insertUser(jdbcClient, "E0002", "user1");

        JdbcPasswordCredentialManager manager = new JdbcPasswordCredentialManager(
                jdbcClient, PasswordEncoderFactories.createDelegatingPasswordEncoder());
        manager.setEnabled(userId, true);

        JdbcPasswordCredentialStore store = new JdbcPasswordCredentialStore(jdbcClient);
        assertThat(store.findByUserId(userId)).isPresent();
        assertThat(store.findByUserId(userId).orElseThrow().getPasswordHash()).isNull();
        assertThat(store.findByUserId(userId).orElseThrow().isEnabled()).isTrue();
    }

    @Test
    void rejectsMissingUser() throws Exception {
        JdbcClient jdbcClient = jdbcClient();
        new UserDirectorySchemaInitializer(jdbcClient).initialize();
        JdbcPasswordCredentialManager manager = new JdbcPasswordCredentialManager(
                jdbcClient, PasswordEncoderFactories.createDelegatingPasswordEncoder());

        assertThatThrownBy(() -> manager.setPassword(999L, "secret"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("user not found");
    }

    private long insertUser(JdbcClient jdbcClient, String employeeNo, String username) {
        jdbcClient.sql("""
                        INSERT INTO ud_user (employee_no, username, create_time, update_time)
                        VALUES (:employeeNo, :username, 1, 1)
                        """)
                .param("employeeNo", employeeNo)
                .param("username", username)
                .update();
        return jdbcClient.sql("SELECT id FROM ud_user WHERE employee_no = :employeeNo")
                .param("employeeNo", employeeNo)
                .query(Long.class)
                .single();
    }

    private JdbcClient jdbcClient() throws Exception {
        Path database = Files.createTempFile(tempDir, "ud-credential", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        return JdbcClient.create(dataSource);
    }
}
