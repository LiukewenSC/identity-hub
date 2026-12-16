package com.cu.identityhub.host.application.internal.repository;

import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.test.support.MybatisTestSupport;
import com.cu.identityhub.host.application.internal.repository.mybatis.mapper.ApplicationPluginInstanceMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证应用插件实例仓储的启用过滤、同插件实例键唯一与硬删除；演示种子已删除，夹具行由本测试自建。
 *
 * @author kewen
 * @since 2026-12-09
 */
class MybatisApplicationPluginInstanceRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void listsAllInstancesIncludingDisabledInStableOrder() {
        MybatisApplicationPluginInstanceRepository repository = repository();

        assertThat(repository.findAllIncludingDisabled())
                .extracting(ApplicationPluginInstanceBo::getApplicationPluginInstanceId)
                .containsExactly("demo-app", "demo-app-b", "identity-hub-oauth2-demo",
                        "identity-hub-oidc-demo", "identity-hub-saml-demo");

        repository.updateEnabled("demo-app", false);

        assertThat(repository.findAllIncludingDisabled()).hasSize(5);
        assertThat(repository.findByApplicationPluginInstanceId("demo-app")).isEmpty();
        assertThat(repository.findByApplicationPluginInstanceIdIncludingDisabled("demo-app")).isPresent();
    }

    @Test
    void findsBatchIncludingDisabledAndShortCircuitsEmpty() {
        MybatisApplicationPluginInstanceRepository repository = repository();
        repository.updateEnabled("demo-app", false);

        // 批量查询含禁用实例（与单查 IncludingDisabled 同口径），不存在的标识不出现。
        assertThat(repository.findByApplicationPluginInstanceIdsIncludingDisabled(
                        java.util.List.of("demo-app", "demo-app-b", "missing-app")))
                .extracting(ApplicationPluginInstanceBo::getApplicationPluginInstanceId)
                .containsExactlyInAnyOrder("demo-app", "demo-app-b");
        // 空集合短路：直接空结果，不查库。
        assertThat(repository.findByApplicationPluginInstanceIdsIncludingDisabled(java.util.List.of())).isEmpty();
        assertThat(repository.findByApplicationPluginInstanceIdsIncludingDisabled(null)).isEmpty();
    }

    @Test
    void findsByPluginAndKeyAndFiltersDisabled() {
        MybatisApplicationPluginInstanceRepository repository = repository();

        assertThat(repository.findByApplicationPluginIdAndKey("oauth2", "demo_app")).isPresent();
        assertThat(repository.findByApplicationPluginIdAndKey("oidc", "identity-hub-oidc-demo")).isPresent();
        assertThat(repository.findByApplicationPluginIdAndKey("oidc", "missing")).isEmpty();

        repository.updateEnabled("demo-app", false);
        assertThat(repository.findByApplicationPluginIdAndKey("oauth2", "demo_app")).isEmpty();
    }

    @Test
    void enforcesUniqueKeyWithinPluginButAllowsAcrossPlugins() {
        MybatisApplicationPluginInstanceRepository repository = repository();

        repository.insert(instance("app-new", "oauth2", "new_client"));
        assertThat(repository.findByApplicationPluginIdAndKey("oauth2", "new_client")).isPresent();

        assertThatThrownBy(() -> repository.insert(instance("app-new-2", "oauth2", "new_client")))
                .isInstanceOf(DataAccessException.class);

        repository.insert(instance("app-new-oidc", "oidc", "new_client"));
        assertThat(repository.findByApplicationPluginIdAndKey("oidc", "new_client")).isPresent();
    }

    @Test
    void updatesNameAndAttributesWithoutChangingIdentityOrKey() {
        MybatisApplicationPluginInstanceRepository repository = repository();
        ApplicationPluginInstanceBo instance = repository.findByApplicationPluginInstanceId("demo-app").orElseThrow();

        instance.setName("Renamed Application");
        instance.setApplicationPluginAttributes("{\"clientSecret\":\"new-secret\"}");
        repository.update(instance);

        ApplicationPluginInstanceBo updated = repository.findByApplicationPluginInstanceId("demo-app").orElseThrow();
        assertThat(updated.getName()).isEqualTo("Renamed Application");
        assertThat(updated.getApplicationPluginAttributes()).contains("new-secret");
        assertThat(updated.getApplicationPluginInstanceKey()).isEqualTo("demo_app");
        assertThat(updated.getApplicationPluginId()).isEqualTo("oauth2");
    }

    @Test
    void hardDeletesInstance() {
        MybatisApplicationPluginInstanceRepository repository = repository();

        repository.deleteByInstanceId("demo-app-b");

        assertThat(repository.findByApplicationPluginInstanceIdIncludingDisabled("demo-app-b")).isEmpty();
        assertThat(repository.findAllIncludingDisabled()).hasSize(4);
    }

    private MybatisApplicationPluginInstanceRepository repository() {
        try {
            Path database = Files.createTempFile(tempDir, "application-plugin-instance", ".db");
            MybatisTestSupport.Context context = MybatisTestSupport.mysql(ApplicationPluginInstanceMapper.class);
            insertFixtures(context.jdbcClient());
            return new MybatisApplicationPluginInstanceRepository(
                    context.mapper(ApplicationPluginInstanceMapper.class));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** 清空种子行并插入本测试自建夹具（与已删除的演示种子同形，便于复用原断言）。 */
    private void insertFixtures(JdbcClient jdbcClient) {
        jdbcClient.sql("DELETE FROM application_plugin_instance").update();
        insertRow(jdbcClient, 10001, "demo-app", "oauth2", "demo_app", "Demo SP Application",
                "{\"clientSecret\":\"demo_secret\",\"redirectUris\":[\"/sp/callback\"],\"scopes\":[\"openid\"]}");
        insertRow(jdbcClient, 10002, "demo-app-b", "oauth2", "demo_app_b", "Demo SP Application B",
                "{\"clientSecret\":\"demo_secret_b\",\"redirectUris\":[\"/sp-b/callback\"],\"scopes\":[\"openid\"]}");
        insertRow(jdbcClient, 10003, "identity-hub-oidc-demo", "oidc", "identity-hub-oidc-demo",
                "OIDC应用示例",
                "{\"clientSecret\":\"identity-hub-oidc-secret\",\"redirectUris\":[\"http://localhost:8080/login/oauth2/code/identity-hub-oidc\"],\"scopes\":[\"openid\",\"profile\",\"email\"]}");
        insertRow(jdbcClient, 10004, "identity-hub-oauth2-demo", "oauth2", "identity-hub-oauth2-demo",
                "OAuth2应用示例",
                "{\"clientSecret\":\"identity-hub-oauth2-secret\",\"redirectUris\":[\"http://localhost:8080/login/oauth2/code/identity-hub-oauth2\"],\"scopes\":[\"read\"]}");
        insertRow(jdbcClient, 10005, "identity-hub-saml-demo", "saml", "identity-hub-saml-sp",
                "SAML应用示例", "{}");
    }

    private void insertRow(JdbcClient jdbcClient, long id, String instanceId, String pluginId,
                           String key, String name, String attributes) {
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
                .param("name", name)
                .param("attributes", attributes)
                .update();
    }

    private ApplicationPluginInstanceBo instance(String instanceId, String pluginId, String key) {
        ApplicationPluginInstanceBo instance = new ApplicationPluginInstanceBo();
        instance.setApplicationPluginInstanceId(instanceId);
        instance.setApplicationPluginId(pluginId);
        instance.setApplicationPluginInstanceKey(key);
        instance.setName(instanceId);
        instance.setEnabled(true);
        instance.setApplicationPluginAttributes("{}");
        return instance;
    }
}
