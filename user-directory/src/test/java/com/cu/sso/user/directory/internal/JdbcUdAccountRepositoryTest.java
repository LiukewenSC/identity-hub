package com.cu.sso.user.directory.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证用户账号仓储支持用户名、UUID、邮箱与手机号查询。
 *
 * @author kewen
 * @since 2026-12-06
 */
class JdbcUdAccountRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void findsAccountsByAllSupportedFields() throws Exception {
        JdbcClient jdbcClient = jdbcClient();
        new UserDirectorySchemaInitializer(jdbcClient).initialize();
        jdbcClient.sql("""
                INSERT INTO ud_account (uuid, username, password_hash, display_name, email, phone)
                VALUES
                    ('usr_admin_001', 'admin', 'hash', 'Administrator', 'admin@example.com', '13800000001'),
                    ('usr_user1_001', 'user1', 'hash', 'Test User One', 'user1@example.com', '13800000002')
                """).update();

        JdbcUdAccountRepository repository = new JdbcUdAccountRepository(jdbcClient);

        assertThat(repository.findByUsername("admin")).map(UdAccount::getUuid).contains("usr_admin_001");
        assertThat(repository.findByUuid("usr_user1_001")).map(UdAccount::getUsername).contains("user1");
        assertThat(repository.findByEmail("admin@example.com")).map(UdAccount::getUuid).contains("usr_admin_001");
        assertThat(repository.findByPhone("13800000002")).map(UdAccount::getUuid).contains("usr_user1_001");
        assertThat(repository.findByUsername("missing")).isEmpty();
        assertThat(repository.findByEmail("missing@example.com")).isEmpty();
        assertThat(repository.findByPhone("00000000000")).isEmpty();
        assertThat(repository.findByUsername("")).isEmpty();
    }

    @Test
    void rejectsDuplicateNonNullPhoneButAllowsMultipleNullPhones() throws Exception {
        JdbcClient jdbcClient = jdbcClient();
        new UserDirectorySchemaInitializer(jdbcClient).initialize();
        jdbcClient.sql("""
                INSERT INTO ud_account (uuid, username, password_hash, phone)
                VALUES ('usr_admin_001', 'admin', 'hash', '13800000001')
                """).update();

        assertThatThrownBy(() -> jdbcClient.sql("""
                INSERT INTO ud_account (uuid, username, password_hash, phone)
                VALUES ('usr_user1_001', 'user1', 'hash', '13800000001')
                """).update())
                .isInstanceOf(DataAccessException.class);

        jdbcClient.sql("""
                INSERT INTO ud_account (uuid, username, password_hash, phone)
                VALUES
                    ('usr_null_001', 'null1', 'hash', NULL),
                    ('usr_null_002', 'null2', 'hash', NULL)
                """).update();

        JdbcUdAccountRepository repository = new JdbcUdAccountRepository(jdbcClient);
        assertThat(repository.findByPhone("13800000001")).map(UdAccount::getUuid)
                .contains("usr_admin_001");
        assertThat(jdbcClient.sql("""
                SELECT COUNT(*) FROM ud_account WHERE phone IS NULL
                """).query(Integer.class).single()).isEqualTo(2);
    }

    private JdbcClient jdbcClient() throws Exception {
        Path database = Files.createTempFile(tempDir, "ud-account-mapping", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        return JdbcClient.create(dataSource);
    }
}
