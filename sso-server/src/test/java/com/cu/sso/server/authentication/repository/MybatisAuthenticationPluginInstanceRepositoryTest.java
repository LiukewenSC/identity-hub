package com.cu.sso.server.authentication.repository;

import com.cu.sso.server.authentication.domain.AuthenticationPluginInstance;
import com.cu.sso.server.support.MybatisTestSupport;
import com.cu.sso.server.authentication.repository.mybatis.mapper.AuthenticationPluginInstanceMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证认证源实例仓储读写插件标识、实例 attributes 和用户映射字段。
 *
 * @author kewen
 * @since 2026-12-05
 */
class MybatisAuthenticationPluginInstanceRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void readsAuthenticationPluginInstances() {
        MybatisAuthenticationPluginInstanceRepository repository = repository();

        AuthenticationPluginInstance password = repository.findByAuthenticationPluginInstanceId("password").orElseThrow();
        AuthenticationPluginInstance oidc = repository.findByAuthenticationPluginInstanceId("oidc").orElseThrow();

        assertThat(password.getAuthenticationPluginId()).isEqualTo("system_plugin_password");
        assertThat(password.getAuthPluginAttributes()).isEqualTo("{}");
        assertThat(password.getUserFieldMapping()).isEqualTo("username");
        assertThat(oidc.getAuthenticationPluginId()).isEqualTo("system_plugin_oidc");
        assertThat(oidc.getAuthPluginAttributes()).contains("instance-a-client");
        assertThat(oidc.getUserFieldMapping()).isEqualTo("username");
        assertThat(repository.findByAuthenticationPluginInstanceUuid("auth_uuid_oidc")).isPresent();
        assertThat(repository.findAll()).extracting(AuthenticationPluginInstance::getAuthenticationPluginInstanceId)
                .containsExactly("password", "oidc", "email-code", "saml", "sms-code");
    }

    @Test
    void updatesAuthenticationPluginInstanceAttributes() {
        MybatisAuthenticationPluginInstanceRepository repository = repository();

        repository.updateAuthPluginAttributes("oidc", "{\"clientId\":\"instance-b-client\"}");

        assertThat(repository.findByAuthenticationPluginInstanceId("oidc").orElseThrow().getAuthPluginAttributes())
                .isEqualTo("{\"clientId\":\"instance-b-client\"}");
    }

    @Test
    void queryIncludesDisabledOnlyInManagementListing() {
        MybatisAuthenticationPluginInstanceRepository repository = repository();

        repository.updateEnabled("password", false);

        assertThat(repository.findAll()).extracting(AuthenticationPluginInstance::getAuthenticationPluginInstanceId)
                .containsExactly("oidc", "email-code", "saml", "sms-code");
        assertThat(repository.findAllIncludingDisabled())
                .extracting(AuthenticationPluginInstance::getAuthenticationPluginInstanceId)
                .containsExactly("password", "oidc", "email-code", "saml", "sms-code");
        assertThat(repository.findByAuthenticationPluginInstanceId("password").orElseThrow().isEnabled()).isFalse();
    }

    @Test
    void insertsUpdatesDeletesAndReusesBusinessId() {
        MybatisAuthenticationPluginInstanceRepository repository = repository();

        AuthenticationPluginInstance created = new AuthenticationPluginInstance();
        created.setAuthenticationPluginInstanceUuid("auth_uuid_custom");
        created.setAuthenticationPluginInstanceId("custom");
        created.setAuthenticationPluginId("system_plugin_password");
        created.setName("Custom Login");
        created.setSecurityLevel(3);
        created.setEnabled(true);
        created.setDisplayOrder(10);
        created.setAuthPluginAttributes("{}");
        created.setUserFieldMapping("email");

        repository.insert(created);

        assertThat(repository.existsByInstanceId("custom")).isTrue();
        assertThat(repository.findByAuthenticationPluginInstanceId("custom").orElseThrow().getName())
                .isEqualTo("Custom Login");

        created.setName("Custom Login Updated");
        created.setSecurityLevel(4);
        created.setEnabled(false);
        created.setDisplayOrder(20);
        created.setAuthPluginAttributes("{\"note\":\"updated\"}");
        created.setUserFieldMapping("phone");
        repository.update(created);

        AuthenticationPluginInstance updated = repository.findByAuthenticationPluginInstanceId("custom").orElseThrow();
        assertThat(updated.getName()).isEqualTo("Custom Login Updated");
        assertThat(updated.getSecurityLevel()).isEqualTo(4);
        assertThat(updated.isEnabled()).isFalse();
        assertThat(updated.getDisplayOrder()).isEqualTo(20);
        assertThat(updated.getAuthPluginAttributes()).isEqualTo("{\"note\":\"updated\"}");
        assertThat(updated.getUserFieldMapping()).isEqualTo("phone");

        repository.updateEnabled("custom", true);
        assertThat(repository.findByAuthenticationPluginInstanceId("custom").orElseThrow().isEnabled()).isTrue();

        repository.deleteByInstanceId("custom");
        assertThat(repository.existsByInstanceId("custom")).isFalse();
        assertThat(repository.findByAuthenticationPluginInstanceId("custom")).isEmpty();

        created.setAuthenticationPluginInstanceUuid("auth_uuid_custom_2");
        created.setEnabled(true);
        repository.insert(created);
        assertThat(repository.existsByInstanceId("custom")).isTrue();
    }

    private MybatisAuthenticationPluginInstanceRepository repository() {
        try {
            Path database = Files.createTempFile(tempDir, "authentication-plugin-instance", ".db");
            MybatisTestSupport.Context context = MybatisTestSupport.sqlite(
                    database, AuthenticationPluginInstanceMapper.class);
            context.jdbcClient().sql("""
                            UPDATE authentication_plugin_instance
                            SET auth_plugin_attributes = '{"clientId":"instance-a-client"}'
                            WHERE authentication_plugin_instance_id = 'oidc'
                            """).update();
            return new MybatisAuthenticationPluginInstanceRepository(
                    context.mapper(AuthenticationPluginInstanceMapper.class));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
