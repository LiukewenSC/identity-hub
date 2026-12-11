package com.cu.identityhub.plugin.notification.sms;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证短信插件 schema 的插件标识和 v1 仅 mock 的 provider 选项。
 *
 * @author kewen
 * @since 2026-12-07
 */
class SmsNotificationSchemaTest {

    @Test
    void schemaMatchesPluginIdAndOnlyOffersMockProvider() throws Exception {
        try (InputStream input = getClass().getResourceAsStream(
                "/META-INF/notification-plugin/system_notify_sms/schema.json")) {
            assertThat(input).isNotNull();
            JsonNode root = new ObjectMapper().readTree(input);

            assertThat(root.get("pluginId").asString()).isEqualTo("system_notify_sms");

            JsonNode provider = null;
            for (JsonNode field : root.get("fields")) {
                if ("provider".equals(field.get("key").asString())) {
                    provider = field;
                }
            }
            assertThat(provider).isNotNull();
            assertThat(provider.get("options")).hasSize(1);
            assertThat(provider.get("options").get(0).get("value").asString()).isEqualTo("mock");
            assertThat(provider.get("default").asString()).isEqualTo("mock");
        }
    }
}
