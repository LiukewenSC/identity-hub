package com.example.logindemo.repository.impl;

import com.example.logindemo.model.UdAccount;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证本地账号仓储支持映射所需的邮箱与手机号查询。
 *
 * @author kewen
 * @since 2026-12-05
 */
class JdbcUdAccountRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void findsAccountsByEmailAndPhoneAndRejectsUnmappedValues() throws Exception {
        JdbcUdAccountRepository repository = repository();

        assertThat(repository.findByEmail("admin@example.com"))
                .map(UdAccount::getUuid).contains("usr_admin_001");
        assertThat(repository.findByPhone("13800000002"))
                .map(UdAccount::getUuid).contains("usr_user1_001");
        assertThat(repository.findByEmail("missing@example.com")).isEmpty();
        assertThat(repository.findByPhone("00000000000")).isEmpty();
    }

    private JdbcUdAccountRepository repository() throws Exception {
        Path database = Files.createTempFile(tempDir, "ud-account-mapping", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        new ResourceDatabasePopulator(new ClassPathResource("db/schema.sql")).execute(dataSource);
        JdbcClient jdbcClient = JdbcClient.create(dataSource);
        jdbcClient.sql("""
                INSERT INTO ud_account (uuid, username, password_hash, display_name, email, phone)
                VALUES
                    ('usr_admin_001', 'admin', 'hash', 'Administrator', 'admin@example.com', '13800000001'),
                    ('usr_user1_001', 'user1', 'hash', 'Test User One', 'user1@example.com', '13800000002')
                """).update();
        return new JdbcUdAccountRepository(jdbcClient);
    }
}
