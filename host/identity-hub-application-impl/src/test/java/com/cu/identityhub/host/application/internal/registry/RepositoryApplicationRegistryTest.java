package com.cu.identityhub.host.application.internal.registry;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.test.support.MybatisTestSupport;
import com.cu.identityhub.host.application.internal.repository.MybatisApplicationPluginInstanceRepository;
import com.cu.identityhub.host.application.internal.repository.mybatis.mapper.ApplicationPluginInstanceMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证通用应用实例注册表按实例标识与插件标识 + 实例键查询，并过滤停用实例与跨插件同键；
 * 演示种子已删除，夹具行由本测试自建。
 *
 * @author kewen
 * @since 2026-12-09
 */
class RepositoryApplicationRegistryTest {

    @TempDir
    Path tempDir;

    @Test
    void findsApplicationByIdAndPluginKey() {
        RepositoryApplicationRegistry registry = registry();

        ApplicationPluginInstanceView demo = registry.findByApplicationPluginInstanceId("demo-app").orElseThrow();
        assertThat(demo.applicationPluginId()).isEqualTo("oauth2");
        assertThat(demo.applicationPluginInstanceKey()).isEqualTo("demo_app");
        assertThat(demo.attributes()).contains("demo_secret");

        assertThat(registry.findByApplicationPluginIdAndKey("oauth2", "demo_app")).isPresent();
        assertThat(registry.findByApplicationPluginIdAndKey("oidc", "identity-hub-oidc-demo")).isPresent();
        assertThat(registry.findByApplicationPluginIdAndKey("oidc", "missing")).isEmpty();
    }

    @Test
    void filtersDisabledApplicationsEverywhere() {
        Fixture fixture = fixture();

        fixture.jdbcClient().sql("""
                        UPDATE application_plugin_instance
                        SET enabled = 0
                        WHERE application_plugin_instance_id = 'demo-app'
                        """).update();

        assertThat(fixture.registry().findByApplicationPluginInstanceId("demo-app")).isEmpty();
        assertThat(fixture.registry().findByApplicationPluginIdAndKey("oauth2", "demo_app")).isEmpty();
    }

    @Test
    void returnsEmptyForBlankInputs() {
        RepositoryApplicationRegistry registry = registry();

        assertThat(registry.findByApplicationPluginInstanceId(null)).isEmpty();
        assertThat(registry.findByApplicationPluginInstanceId(" ")).isEmpty();
        assertThat(registry.findByApplicationPluginIdAndKey(null, "demo_app")).isEmpty();
        assertThat(registry.findByApplicationPluginIdAndKey("oauth2", null)).isEmpty();
    }

    private RepositoryApplicationRegistry registry() {
        return fixture().registry();
    }

    private Fixture fixture() {
        try {
            Path database = Files.createTempFile(tempDir, "application-registry", ".db");
            MybatisTestSupport.Context context = MybatisTestSupport.mysql(ApplicationPluginInstanceMapper.class);
            insertFixtures(context.jdbcClient());
            MybatisApplicationPluginInstanceRepository repository = new MybatisApplicationPluginInstanceRepository(
                    context.mapper(ApplicationPluginInstanceMapper.class));
            return new Fixture(context.jdbcClient(), new RepositoryApplicationRegistry(repository));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** 清空种子行并插入本测试自建夹具（与已删除的演示种子同形，便于复用原断言）。 */
    private void insertFixtures(JdbcClient jdbcClient) {
        jdbcClient.sql("DELETE FROM application_plugin_instance").update();
        insertRow(jdbcClient, 10001, "demo-app", "oauth2", "demo_app",
                "{\"clientSecret\":\"demo_secret\",\"redirectUris\":[\"/sp/callback\"],\"scopes\":[\"openid\"]}");
        insertRow(jdbcClient, 10003, "identity-hub-oidc-demo", "oidc", "identity-hub-oidc-demo",
                "{\"clientSecret\":\"identity-hub-oidc-secret\",\"redirectUris\":[\"http://localhost:8080/login/oauth2/code/identity-hub-oidc\"],\"scopes\":[\"openid\",\"profile\",\"email\"]}");
    }

    private void insertRow(JdbcClient jdbcClient, long id, String instanceId, String pluginId,
                           String key, String attributes) {
        jdbcClient.sql("""
                        INSERT INTO application_plugin_instance
                          (id, application_plugin_instance_id, application_plugin_id,
                           application_plugin_instance_key, name, enabled,
                           application_plugin_attributes, create_time, update_time)
                        VALUES (:id, :instanceId, :pluginId, :key, :name, 1, :attributes, 1700000000000, 1700000000000)
                        """)
                .param("id", id)
                .param("instanceId", instanceId)
                .param("pluginId", pluginId)
                .param("key", key)
                .param("name", instanceId)
                .param("attributes", attributes)
                .update();
    }

    private record Fixture(JdbcClient jdbcClient, RepositoryApplicationRegistry registry) {
    }
}
