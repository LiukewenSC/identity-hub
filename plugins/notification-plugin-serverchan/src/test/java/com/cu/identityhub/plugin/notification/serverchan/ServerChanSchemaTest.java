package com.cu.identityhub.plugin.notification.serverchan;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 ServerChan 插件 schema 的插件标识、SendKey 密钥标记和字段类型。
 *
 * @author kewen
 * @since 2026-12-09
 */
class ServerChanSchemaTest {

    @Test
    void schemaMatchesPluginIdAndKeepsSendKeySecret() throws Exception {
        try (InputStream input = getClass().getResourceAsStream(
                "/META-INF/notification-plugin/system_notify_serverchan/schema.json")) {
            assertThat(input).isNotNull();
            JsonNode root = new ObjectMapper().readTree(input);

            assertThat(root.get("pluginId").asString()).isEqualTo("system_notify_serverchan");

            JsonNode sendKey = field(root, "sendKey");
            assertThat(sendKey).isNotNull();
            assertThat(sendKey.get("required").asBoolean()).isTrue();
            assertThat(sendKey.get("secret").asBoolean()).isTrue();
            assertThat(sendKey.has("default")).isFalse();
            assertThat(sendKey.get("pattern").asString())
                    .isEqualTo("^scx-[0-9]+-[A-Za-z0-9]{24}$");

            JsonNode tags = field(root, "tags");
            assertThat(tags).isNotNull();
            assertThat(tags.get("type").asString()).isEqualTo("string-list");

            JsonNode timeout = field(root, "timeoutMillis");
            assertThat(timeout).isNotNull();
            assertThat(timeout.get("type").asString()).isEqualTo("number");
            assertThat(timeout.get("default").asInt()).isEqualTo(5000);
            assertThat(timeout.get("min").asInt()).isEqualTo(1000);
            assertThat(timeout.get("max").asInt()).isEqualTo(60000);
        }
    }

    private JsonNode field(JsonNode root, String key) {
        for (JsonNode field : root.get("fields")) {
            if (key.equals(field.get("key").asString())) {
                return field;
            }
        }
        return null;
    }
}
