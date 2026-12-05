package com.example.logindemo.config;

import com.example.logindemo.repository.impl.JdbcUdAccountRepository;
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
 * 验证旧 Mock 数据清理与 OIDC 种子修复的幂等性。
 *
 * @author kewen
 * @since 2026-12-05
 */
class DataInitializerTest {

    @TempDir
    Path tempDir;

    @Test
    void removesLegacyMockSeedAndIsIdempotent() throws Exception {
        Path database = Files.createTempFile(tempDir, "seed-upgrade", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        new ResourceDatabasePopulator(new ClassPathResource("db/schema.sql")).execute(dataSource);
        JdbcClient jdbcClient = JdbcClient.create(dataSource);
        jdbcClient.sql("""
                INSERT INTO ud_account (uuid, username, password_hash)
                VALUES ('usr_admin_001', 'admin', 'PLACEHOLDER_HASH')
                """).update();
        jdbcClient.sql("""
                INSERT INTO enterprise_auth
                    (enterprise_auth_uuid, enterprise_auth_id, auth_id, name, auth_type, security_level, enabled, display_order)
                VALUES ('auth_uuid_mock_oidc', 'mock_oidc', 'system_plugin_mock_oidc',
                        'Mock OIDC Login', 'REDIRECT', 5, 1, 2)
                """).update();
        jdbcClient.sql("""
                INSERT INTO auth_trace
                    (trace_id, auth_id, enterprise_auth_uuid, enterprise_auth_id,
                     login_state_id, status, auth_success, created_at, expires_at)
                VALUES ('mock-trace', 'system_plugin_mock_oidc', 'auth_uuid_mock_oidc',
                        'mock_oidc', 'mock-login', 'AUTHENTICATED', 1, 1, 4102444800)
                """).update();
        jdbcClient.sql("""
                INSERT INTO login_state
                    (login_state_id, stage, step1_authn_source_uuid, created_at, expires_at)
                VALUES ('mock-login', 'LOGIN_COMPLETE', 'auth_uuid_mock_oidc', 1, 4102444800)
                """).update();
        jdbcClient.sql("""
                INSERT INTO login_state_binding
                    (login_state_id, binding_token_hash, created_at, expires_at)
                VALUES ('mock-login', 'hash', 1, 4102444800)
                """).update();
        jdbcClient.sql("""
                INSERT INTO login_session
                    (session_id, ud_account_uuid, finish_auth_ids, created_at, expires_at)
                VALUES ('mock-session', 'usr_admin_001', '["auth_uuid_mock_oidc"]', 1, 4102444800)
                """).update();

        AppProperties properties = properties();
        DataInitializer initializer = new DataInitializer(
                new JdbcUdAccountRepository(jdbcClient), jdbcClient, properties);

        initializer.run();
        initializer.run();

        assertThat(jdbcClient.sql("""
                SELECT COUNT(*) FROM enterprise_auth
                WHERE enterprise_auth_uuid = 'auth_uuid_mock_oidc'
                   OR enterprise_auth_id = 'mock_oidc'
                   OR auth_id = 'system_plugin_mock_oidc'
                """).query(Integer.class).single()).isZero();
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM auth_trace WHERE trace_id='mock-trace'")
                .query(Integer.class).single()).isZero();
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM login_state WHERE login_state_id='mock-login'")
                .query(Integer.class).single()).isZero();
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM login_state_binding WHERE login_state_id='mock-login'")
                .query(Integer.class).single()).isZero();
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM login_session WHERE session_id='mock-session'")
                .query(Integer.class).single()).isZero();
        assertThat(jdbcClient.sql("""
                SELECT COUNT(*) FROM enterprise_auth
                WHERE enterprise_auth_uuid = 'auth_uuid_oidc'
                  AND enterprise_auth_id = 'oidc'
                  AND auth_id = 'system_plugin_oidc'
                """).query(Integer.class).single()).isEqualTo(1);
        assertThat(jdbcClient.sql("""
                SELECT COUNT(*) FROM external_identity
                WHERE auth_id = 'system_plugin_oidc'
                  AND issuer = 'http://localhost:9010'
                  AND sub = 'admin'
                  AND user_uuid = 'usr_admin_001'
                """).query(Integer.class).single()).isEqualTo(1);
    }

    private AppProperties properties() {
        AppProperties properties = new AppProperties();
        AppProperties.Oidc oidc = properties.getOidc();
        oidc.setIssuer("http://localhost:9010");
        oidc.setClientId("login-plugins-demo");
        oidc.setClientSecret("secret");
        oidc.setRedirectUri("http://localhost:9001/api/bff/v2.0/public/authenticate/oidc/callback");
        return properties;
    }
}
