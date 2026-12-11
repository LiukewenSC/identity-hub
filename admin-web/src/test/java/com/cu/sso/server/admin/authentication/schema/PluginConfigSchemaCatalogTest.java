package com.cu.sso.server.admin.authentication.schema;

import com.cu.sso.plugin.core.AuthenticationPlugin;
import com.cu.sso.plugin.core.DefaultPluginRegistry;
import com.cu.sso.plugin.core.PluginRegistry;
import com.cu.sso.plugin.core.model.AuthenticationPluginInstanceView;
import com.cu.sso.plugin.core.model.AuthType;
import com.cu.sso.server.admin.pluginconfig.PluginConfigSchemaStatus;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 schema 目录的启动加载行为：合法/缺失/非法分别标记，不抛异常影响启动。
 */
class PluginConfigSchemaCatalogTest {

    @Test
    void loadsValidMissingAndInvalidSchemasWithoutThrowing() {
        PluginRegistry registry = new DefaultPluginRegistry(List.of(
                new TestPlugin("test_plugin", "schemas/valid-schema.json"),
                new TestPlugin("test_invalid", "schemas/invalid-schema.json"),
                new TestPlugin("test_missing", "schemas/missing.json"),
                new TestPlugin("test_blank", null)));

        PluginConfigSchemaCatalog catalog = new PluginConfigSchemaCatalog(registry, new ObjectMapper());

        assertThat(catalog.find("test_plugin").status()).isEqualTo(PluginConfigSchemaStatus.OK);
        assertThat(catalog.find("test_plugin").schema().fields()).hasSize(1);

        assertThat(catalog.find("test_invalid").status()).isEqualTo(PluginConfigSchemaStatus.INVALID);
        assertThat(catalog.find("test_invalid").error()).contains("unknown schema property");

        assertThat(catalog.find("test_missing").status()).isEqualTo(PluginConfigSchemaStatus.MISSING);
        assertThat(catalog.find("test_blank").status()).isEqualTo(PluginConfigSchemaStatus.MISSING);
        assertThat(catalog.find("not_registered").status()).isEqualTo(PluginConfigSchemaStatus.MISSING);
    }

    private static final class TestPlugin implements AuthenticationPlugin {

        private final String pluginId;
        private final String schemaLocation;

        private TestPlugin(String pluginId, String schemaLocation) {
            this.pluginId = pluginId;
            this.schemaLocation = schemaLocation;
        }

        @Override
        public String authenticationPluginId() {
            return pluginId;
        }

        @Override
        public String displayName() {
            return pluginId;
        }

        @Override
        public AuthType authType() {
            return AuthType.INLINE;
        }

        @Override
        public String buildAuthUrl(AuthenticationPluginInstanceView instanceView, String traceId, String redirectUri) {
            return "";
        }

        @Override
        public String configSchemaLocation() {
            return schemaLocation;
        }
    }
}
