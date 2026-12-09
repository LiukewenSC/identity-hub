package com.cu.sso.server.application.registry;

import com.cu.sso.application.core.model.ApplicationPluginInstanceView;
import com.cu.sso.server.support.MybatisTestSupport;
import com.cu.sso.server.application.repository.MybatisApplicationPluginInstanceRepository;
import com.cu.sso.server.application.repository.mybatis.mapper.ApplicationPluginInstanceMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证通用应用实例注册表按实例标识、插件标识 + 实例键、默认应用查询，
 * 并过滤停用实例与跨插件同键。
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
        assertThat(demo.getApplicationPluginId()).isEqualTo("oauth2");
        assertThat(demo.getApplicationPluginInstanceKey()).isEqualTo("demo_app");
        assertThat(demo.getAttributes()).contains("demo_secret");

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
        assertThat(fixture.registry().findDefault()).isEmpty();
    }

    @Test
    void findsDefaultApplication() {
        RepositoryApplicationRegistry registry = registry();

        ApplicationPluginInstanceView defaultApp = registry.findDefault().orElseThrow();

        assertThat(defaultApp.getApplicationPluginInstanceId()).isEqualTo("demo-app");
        assertThat(defaultApp.getApplicationPluginInstanceKey()).isEqualTo("demo_app");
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
            MybatisTestSupport.Context context = MybatisTestSupport.sqlite(
                    database, ApplicationPluginInstanceMapper.class);
            MybatisApplicationPluginInstanceRepository repository = new MybatisApplicationPluginInstanceRepository(
                    context.mapper(ApplicationPluginInstanceMapper.class));
            return new Fixture(context.jdbcClient(), new RepositoryApplicationRegistry(repository));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private record Fixture(JdbcClient jdbcClient, RepositoryApplicationRegistry registry) {
    }
}
