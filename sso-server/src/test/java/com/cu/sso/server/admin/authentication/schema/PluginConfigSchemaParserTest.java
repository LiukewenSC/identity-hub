package com.cu.sso.server.admin.authentication.schema;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证插件 schema 的通用格式校验：内置 OIDC/Password schema、pluginId 匹配、
 * 字段唯一性、类型白名单、options、secret 默认值和未知属性拒绝。
 */
class PluginConfigSchemaParserTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void parsesBundledOidcSchema() throws Exception {
        PluginConfigSchema schema = parse("META-INF/authentication-plugin/system_plugin_oidc/schema.json",
                "system_plugin_oidc");

        assertThat(schema.schemaVersion()).isEqualTo(1);
        assertThat(schema.pluginId()).isEqualTo("system_plugin_oidc");
        assertThat(schema.fields()).extracting(PluginConfigField::key)
                .containsExactly("issuer", "clientId", "clientSecret", "redirectUri", "scopes");
        PluginConfigField secret = schema.fields().stream()
                .filter(field -> "clientSecret".equals(field.key()))
                .findFirst().orElseThrow();
        assertThat(secret.secret()).isTrue();
        assertThat(secret.defaultValue()).isNull();
    }

    @Test
    void parsesBundledPasswordSchema() throws Exception {
        PluginConfigSchema schema = parse("META-INF/authentication-plugin/system_plugin_password/schema.json",
                "system_plugin_password");

        assertThat(schema.pluginId()).isEqualTo("system_plugin_password");
        assertThat(schema.fields()).isEmpty();
    }

    @Test
    void rejectsPluginIdMismatch() {
        assertThatThrownBy(() -> parse("schemas/valid-schema.json", "other_plugin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("pluginId");
    }

    @Test
    void rejectsDuplicateFieldKey() {
        String json = """
                {
                  "schemaVersion": 1,
                  "pluginId": "test_plugin",
                  "fields": [
                    {"key": "a", "label": "A", "type": "text"},
                    {"key": "a", "label": "A2", "type": "text"}
                  ]
                }
                """;

        assertThatThrownBy(() -> parseJson(json, "test_plugin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("duplicate field key");
    }

    @Test
    void rejectsUnsupportedType() {
        String json = """
                {
                  "schemaVersion": 1,
                  "pluginId": "test_plugin",
                  "fields": [{"key": "a", "label": "A", "type": "password"}]
                }
                """;

        assertThatThrownBy(() -> parseJson(json, "test_plugin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("unsupported field type");
    }

    @Test
    void rejectsSelectWithoutOptions() {
        String json = """
                {
                  "schemaVersion": 1,
                  "pluginId": "test_plugin",
                  "fields": [{"key": "a", "label": "A", "type": "select"}]
                }
                """;

        assertThatThrownBy(() -> parseJson(json, "test_plugin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("options are required");
    }

    @Test
    void rejectsSecretDefault() {
        String json = """
                {
                  "schemaVersion": 1,
                  "pluginId": "test_plugin",
                  "fields": [{"key": "a", "label": "A", "type": "text", "secret": true, "default": "secret"}]
                }
                """;

        assertThatThrownBy(() -> parseJson(json, "test_plugin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must not declare a default");
    }

    @Test
    void rejectsUnknownFieldProperty() {
        String json = """
                {
                  "schemaVersion": 1,
                  "pluginId": "test_plugin",
                  "fields": [{"key": "a", "label": "A", "type": "text", "requird": true}]
                }
                """;

        assertThatThrownBy(() -> parseJson(json, "test_plugin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("unknown field property");
    }

    @Test
    void rejectsInvalidDefaultType() {
        String json = """
                {
                  "schemaVersion": 1,
                  "pluginId": "test_plugin",
                  "fields": [{"key": "a", "label": "A", "type": "number", "default": "not-a-number"}]
                }
                """;

        assertThatThrownBy(() -> parseJson(json, "test_plugin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("default must be a number");
    }

    private PluginConfigSchema parse(String location, String pluginId) throws Exception {
        ClassPathResource resource = new ClassPathResource(location);
        try (InputStream inputStream = resource.getInputStream()) {
            return PluginConfigSchemaParser.parse(objectMapper.readTree(inputStream), pluginId);
        }
    }

    private PluginConfigSchema parseJson(String json, String pluginId) {
        return PluginConfigSchemaParser.parse(objectMapper.readTree(json), pluginId);
    }
}
