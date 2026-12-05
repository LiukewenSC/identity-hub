package com.example.logindemo.repository.impl;

import com.example.logindemo.model.ExternalIdentity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证外部身份绑定的精确查询与唯一约束。
 *
 * @author kewen
 * @since 2026-12-05
 */
class JdbcExternalIdentityRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void findsOnlyExactAuthIdIssuerAndSubBinding() throws Exception {
        JdbcExternalIdentityRepository repository = repository();
        repository.save(identity("identity-1", "system_plugin_oidc", "http://localhost:9010", "admin"));

        assertThat(repository.findByAuthIdAndIssuerAndSub(
                "system_plugin_oidc", "http://localhost:9010", "admin"))
                .isPresent()
                .get().extracting(ExternalIdentity::getUserUuid).isEqualTo("usr_admin_001");
        assertThat(repository.findByAuthIdAndIssuerAndSub(
                "system_plugin_oidc", "http://localhost:9011", "admin")).isEmpty();
        assertThat(repository.findByAuthIdAndIssuerAndSub(
                "system_plugin_saml", "http://localhost:9010", "admin")).isEmpty();
    }

    @Test
    void rejectsDuplicateBinding() throws Exception {
        JdbcExternalIdentityRepository repository = repository();
        repository.save(identity("identity-1", "system_plugin_oidc", "http://localhost:9010", "admin"));

        assertThatThrownBy(() -> repository.save(
                identity("identity-2", "system_plugin_oidc", "http://localhost:9010", "admin")))
                .isInstanceOf(RuntimeException.class);
    }

    private JdbcExternalIdentityRepository repository() throws Exception {
        Path database = Files.createTempFile(tempDir, "external-identity", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        new ResourceDatabasePopulator(new ClassPathResource("db/schema.sql")).execute(dataSource);
        JdbcClient jdbcClient = JdbcClient.create(dataSource);
        jdbcClient.sql("""
                INSERT INTO ud_account (uuid, username, password_hash)
                VALUES ('usr_admin_001', 'admin', 'x')
                """).update();
        return new JdbcExternalIdentityRepository(jdbcClient);
    }

    private ExternalIdentity identity(String id, String authId, String issuer, String sub) {
        ExternalIdentity identity = new ExternalIdentity();
        identity.setId(id);
        identity.setAuthId(authId);
        identity.setIssuer(issuer);
        identity.setSub(sub);
        identity.setUserUuid("usr_admin_001");
        identity.setCreatedAt(1);
        return identity;
    }
}
