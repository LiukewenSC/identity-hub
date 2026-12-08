package com.cu.sso.server.repository.impl;

import com.cu.sso.server.model.ApplicationPluginInstance;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证应用插件实例仓储的启用过滤、同插件实例键唯一、默认唯一与硬删除。
 */
class JdbcApplicationPluginInstanceRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void listsAllInstancesIncludingDisabledInStableOrder() {
        JdbcApplicationPluginInstanceRepository repository = repository();

        assertThat(repository.findAllIncludingDisabled())
                .extracting(ApplicationPluginInstance::getApplicationPluginInstanceId)
                .containsExactly("demo-app", "demo-app-b", "identity-hub-oauth2-demo",
                        "identity-hub-oidc-demo", "identity-hub-saml-demo");

        repository.updateEnabled("demo-app", false);

        assertThat(repository.findAllIncludingDisabled()).hasSize(5);
        assertThat(repository.findByApplicationPluginInstanceId("demo-app")).isEmpty();
        assertThat(repository.findByApplicationPluginInstanceIdIncludingDisabled("demo-app")).isPresent();
    }

    @Test
    void findsByPluginAndKeyAndFiltersDisabled() {
        JdbcApplicationPluginInstanceRepository repository = repository();

        assertThat(repository.findByApplicationPluginIdAndKey("oauth2", "demo_app")).isPresent();
        assertThat(repository.findByApplicationPluginIdAndKey("oidc", "identity-hub-oidc-demo")).isPresent();
        assertThat(repository.findByApplicationPluginIdAndKey("oidc", "missing")).isEmpty();

        repository.updateEnabled("demo-app", false);
        assertThat(repository.findByApplicationPluginIdAndKey("oauth2", "demo_app")).isEmpty();
    }

    @Test
    void enforcesUniqueKeyWithinPluginButAllowsAcrossPlugins() {
        JdbcApplicationPluginInstanceRepository repository = repository();

        repository.insert(instance("app-new", "oauth2", "new_client", false));
        assertThat(repository.findByApplicationPluginIdAndKey("oauth2", "new_client")).isPresent();

        assertThatThrownBy(() -> repository.insert(instance("app-new-2", "oauth2", "new_client", false)))
                .isInstanceOf(DataAccessException.class);

        repository.insert(instance("app-new-oidc", "oidc", "new_client", false));
        assertThat(repository.findByApplicationPluginIdAndKey("oidc", "new_client")).isPresent();
    }

    @Test
    void enforcesAtMostOneDefault() {
        JdbcApplicationPluginInstanceRepository repository = repository();

        assertThatThrownBy(() -> repository.insert(instance("app-default-2", "oauth2", "default_2", true)))
                .isInstanceOf(DataAccessException.class);

        repository.clearDefault();
        assertThat(repository.findDefault()).isEmpty();

        repository.updateDefault("demo-app-b", true);
        assertThat(repository.findDefault()).isPresent()
                .get()
                .extracting(ApplicationPluginInstance::getApplicationPluginInstanceId)
                .isEqualTo("demo-app-b");
    }

    @Test
    void updatesNameAndAttributesWithoutChangingIdentityOrKey() {
        JdbcApplicationPluginInstanceRepository repository = repository();
        ApplicationPluginInstance instance = repository.findByApplicationPluginInstanceId("demo-app").orElseThrow();

        instance.setName("Renamed Application");
        instance.setApplicationPluginAttributes("{\"clientSecret\":\"new-secret\"}");
        repository.update(instance);

        ApplicationPluginInstance updated = repository.findByApplicationPluginInstanceId("demo-app").orElseThrow();
        assertThat(updated.getName()).isEqualTo("Renamed Application");
        assertThat(updated.getApplicationPluginAttributes()).contains("new-secret");
        assertThat(updated.getApplicationPluginInstanceKey()).isEqualTo("demo_app");
        assertThat(updated.getApplicationPluginId()).isEqualTo("oauth2");
    }

    @Test
    void hardDeletesInstance() {
        JdbcApplicationPluginInstanceRepository repository = repository();

        repository.deleteByInstanceId("demo-app-b");

        assertThat(repository.findByApplicationPluginInstanceIdIncludingDisabled("demo-app-b")).isEmpty();
        assertThat(repository.findAllIncludingDisabled()).hasSize(4);
    }

    private JdbcApplicationPluginInstanceRepository repository() {
        return new JdbcApplicationPluginInstanceRepository(jdbcClient());
    }

    private ApplicationPluginInstance instance(String instanceId, String pluginId, String key, boolean isDefault) {
        ApplicationPluginInstance instance = new ApplicationPluginInstance();
        instance.setApplicationPluginInstanceUuid(UUID.randomUUID().toString());
        instance.setApplicationPluginInstanceId(instanceId);
        instance.setApplicationPluginId(pluginId);
        instance.setApplicationPluginInstanceKey(key);
        instance.setName(instanceId);
        instance.setEnabled(true);
        instance.setDefault(isDefault);
        instance.setApplicationPluginAttributes("{}");
        return instance;
    }

    private JdbcClient jdbcClient() {
        try {
            Path database = Files.createTempFile(tempDir, "application-plugin-instance", ".db");
            DriverManagerDataSource dataSource = new DriverManagerDataSource(
                    "jdbc:sqlite:" + database.toAbsolutePath());
            new ResourceDatabasePopulator(
                    new ClassPathResource("db/schema.sql"),
                    new ClassPathResource("db/data.sql")).execute(dataSource);
            return JdbcClient.create(dataSource);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
