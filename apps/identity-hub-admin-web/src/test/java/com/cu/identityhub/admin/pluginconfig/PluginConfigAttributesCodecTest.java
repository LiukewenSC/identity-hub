package com.cu.identityhub.admin.pluginconfig;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import com.cu.identityhub.core.exception.BusinessException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 schema 条件字段的通用编解码：创建跳过不可见必填字段、更新清理不可见密钥、
 * 详情隐藏不可见字段，并继续遵守现有必填与密钥 keep/replace/clear 语义。
 *
 * @author kewen
 * @since 2026-12-09
 */
class PluginConfigAttributesCodecTest {

    private static final String SCHEMA_JSON = """
            {
              "schemaVersion": 1,
              "pluginId": "test_plugin",
              "fields": [
                {"key": "mode", "label": "Mode", "type": "select", "default": "own",
                 "options": [
                   {"value": "own", "label": "Own"},
                   {"value": "notification", "label": "Notification"}
                 ]},
                {"key": "host", "label": "Host", "type": "text", "required": true,
                 "visibleWhen": {"key": "mode", "equals": "own"}},
                {"key": "password", "label": "Password", "type": "text", "secret": true,
                 "visibleWhen": {"key": "mode", "equals": "own"}},
                {"key": "codeLength", "label": "Code Length", "type": "number", "default": 6}
              ]
            }
            """;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private final PluginConfigAttributesCodec codec = new PluginConfigAttributesCodec(objectMapper);

    @Test
    void createSkipsInvisibleRequiredAndSecretFields() throws Exception {
        ObjectNode attributes = codec.buildForCreate(schema(), Map.of(
                "mode", "notification",
                "host", "smtp.example.com",
                "password", "secret",
                "codeLength", 8), AuthenticationPluginErrors.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG);

        assertThat(attributes.has("mode")).isTrue();
        assertThat(attributes.get("mode").asString()).isEqualTo("notification");
        assertThat(attributes.has("host")).isFalse();
        assertThat(attributes.has("password")).isFalse();
        assertThat(attributes.get("codeLength").asInt()).isEqualTo(8);
    }

    @Test
    void createRequiresVisibleRequiredField() throws Exception {
        assertThatThrownBy(() -> codec.buildForCreate(schema(), Map.of(
                "mode", "own", "codeLength", 6),
                AuthenticationPluginErrors.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("host: REQUIRED");
    }

    @Test
    void createUsesSchemaDefaultForVisibility() throws Exception {
        ObjectNode attributes = codec.buildForCreate(schema(), Map.of("host", "smtp.example.com"),
                AuthenticationPluginErrors.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG);

        assertThat(attributes.has("host")).isTrue();
        assertThat(attributes.has("mode")).isFalse();
    }

    @Test
    void updateRemovesFieldsWhenModeBecomesNotification() throws Exception {
        String existing = """
                {"mode":"own","host":"smtp.example.com","password":"secret","codeLength":8}
                """;

        ObjectNode attributes = codec.mergeForUpdate(schema(), existing,
                Map.of("mode", "notification", "codeLength", 8),
                AuthenticationPluginErrors.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG);

        assertThat(attributes.get("mode").asString()).isEqualTo("notification");
        assertThat(attributes.has("host")).isFalse();
        assertThat(attributes.has("password")).isFalse();
        assertThat(attributes.get("codeLength").asInt()).isEqualTo(8);
    }

    @Test
    void updateRequiresChannelFieldsWhenSwitchingBackToOwn() throws Exception {
        String existing = """
                {"mode":"notification","codeLength":8}
                """;

        assertThatThrownBy(() -> codec.mergeForUpdate(schema(), existing,
                Map.of("mode", "own"),
                AuthenticationPluginErrors.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("host: REQUIRED");
    }

    @Test
    void detailHidesInvisibleFieldsAndSecretStates() throws Exception {
        String attributes = """
                {"mode":"notification","host":"smtp.example.com","password":"secret","codeLength":8}
                """;

        assertThat(codec.visibleValues(schema(), attributes))
                .containsOnlyKeys("mode", "codeLength");
        assertThat(codec.secretStates(schema(), attributes)).isEmpty();
    }

    @Test
    void detailReturnsVisibleSecretState() throws Exception {
        String attributes = """
                {"mode":"own","host":"smtp.example.com","password":"secret"}
                """;

        assertThat(codec.secretStates(schema(), attributes))
                .containsEntry("password", true);
        assertThat(codec.visibleValues(schema(), attributes))
                .containsKeys("mode", "host")
                .doesNotContainKey("password");
    }

    private PluginConfigSchema schema() throws Exception {
        return PluginConfigSchemaParser.parse(objectMapper.readTree(SCHEMA_JSON), "test_plugin");
    }
}
