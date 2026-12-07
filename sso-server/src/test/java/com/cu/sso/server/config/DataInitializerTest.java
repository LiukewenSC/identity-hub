package com.cu.sso.server.config;

import com.cu.sso.server.repository.impl.JdbcAuthenticationPluginInstanceRepository;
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
 * 验证启动数据初始化的幂等性与本地密钥注入。
 *
 * @author kewen
 * @since 2026-12-05
 */
class DataInitializerTest {

    @TempDir
    Path tempDir;

    @Test
    void injectsLocalOidcClientSecretOnce() throws Exception {
        JdbcClient jdbcClient = createJdbcClient();
        jdbcClient.sql("""
                INSERT INTO authentication_plugin_instance (
                  authentication_plugin_instance_uuid, authentication_plugin_instance_id, authentication_plugin_id,
                  name, security_level, enabled, display_order,
                  auth_plugin_attributes, user_field_mapping
                ) VALUES (
                  'auth_uuid_oidc', 'oidc', 'system_plugin_oidc', 'OIDC Login',
                  5, 1, 2,
                  '{"issuer":"http://localhost:9010","clientId":"login-plugins-demo","clientSecret":"local-dev-secret","redirectUri":"http://localhost:9001/callback","scopes":["openid"]}',
                  'username'
                )
                """).update();
        Path secretFile = tempDir.resolve("oidc-client-secret.txt");
        Files.writeString(secretFile, "local-secret\n");

        AppProperties properties = new AppProperties();
        properties.setOidcClientSecretFile(secretFile.toString());
        DataInitializer initializer = createInitializer(jdbcClient, properties);
        initializer.run();
        String firstAttributes = jdbcClient.sql(
                        "SELECT auth_plugin_attributes FROM authentication_plugin_instance WHERE authentication_plugin_instance_id = 'oidc'")
                .query(String.class).single();
        initializer.run();
        String secondAttributes = jdbcClient.sql(
                        "SELECT auth_plugin_attributes FROM authentication_plugin_instance WHERE authentication_plugin_instance_id = 'oidc'")
                .query(String.class).single();

        assertThat(firstAttributes).contains("\"clientSecret\":\"local-secret\"");
        assertThat(secondAttributes).isEqualTo(firstAttributes);
    }

    @Test
    void injectsEmailCodeSmtpConfigOnlyWhenInstanceIsUnconfigured() throws Exception {
        JdbcClient jdbcClient = createJdbcClient();
        insertEmailInstance(jdbcClient, "{}");
        Path configFile = tempDir.resolve("email-code-config.json");
        Files.writeString(configFile, """
                {"smtpHost":"smtp.example.com","smtpPort":587,"smtpStarttls":true,
                 "fromAddress":"noreply@example.com","smtpUsername":"noreply@example.com",
                 "smtpPassword":"local-secret"}
                """);

        AppProperties properties = new AppProperties();
        properties.setEmailCodeConfigFile(configFile.toString());
        DataInitializer initializer = createInitializer(jdbcClient, properties);
        initializer.run();
        String firstAttributes = emailAttributes(jdbcClient);
        initializer.run();
        String secondAttributes = emailAttributes(jdbcClient);

        assertThat(firstAttributes).contains("\"smtpHost\":\"smtp.example.com\"");
        assertThat(firstAttributes).contains("\"smtpPassword\":\"local-secret\"");
        assertThat(secondAttributes).isEqualTo(firstAttributes);
    }

    @Test
    void doesNotOverwriteConsoleManagedEmailConfig() throws Exception {
        JdbcClient jdbcClient = createJdbcClient();
        insertEmailInstance(jdbcClient, "{\"smtpHost\":\"console.example.com\"}");
        Path configFile = tempDir.resolve("email-code-config.json");
        Files.writeString(configFile, """
                {"smtpHost":"file.example.com","smtpPort":587,"fromAddress":"noreply@example.com"}
                """);

        AppProperties properties = new AppProperties();
        properties.setEmailCodeConfigFile(configFile.toString());
        createInitializer(jdbcClient, properties).run();

        assertThat(emailAttributes(jdbcClient)).isEqualTo("{\"smtpHost\":\"console.example.com\"}");
    }

    private void insertEmailInstance(JdbcClient jdbcClient, String attributes) {
        jdbcClient.sql("""
                INSERT INTO authentication_plugin_instance (
                  authentication_plugin_instance_uuid, authentication_plugin_instance_id, authentication_plugin_id,
                  name, security_level, enabled, display_order, auth_plugin_attributes, user_field_mapping
                ) VALUES (
                  'auth_uuid_email_code', 'email-code', 'system_plugin_email_code', 'Email Code Login',
                  5, 1, 3, :attributes, 'email'
                )
                """).param("attributes", attributes).update();
    }

    private String emailAttributes(JdbcClient jdbcClient) {
        return jdbcClient.sql("""
                SELECT auth_plugin_attributes FROM authentication_plugin_instance
                WHERE authentication_plugin_instance_id = 'email-code'
                """).query(String.class).single();
    }

    private JdbcClient createJdbcClient() throws Exception {
        Path database = Files.createTempFile(tempDir, "data-initializer", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        new ResourceDatabasePopulator(new ClassPathResource("db/schema.sql")).execute(dataSource);
        return JdbcClient.create(dataSource);
    }

    private DataInitializer createInitializer(JdbcClient jdbcClient, AppProperties properties) {
        return new DataInitializer(
                new JdbcAuthenticationPluginInstanceRepository(jdbcClient),
                properties);
    }
}
