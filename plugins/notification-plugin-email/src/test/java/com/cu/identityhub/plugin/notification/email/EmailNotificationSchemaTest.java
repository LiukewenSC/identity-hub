package com.cu.identityhub.plugin.notification.email;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证邮件插件 schema 的插件标识、密码密钥标记和无默认值约束。
 *
 * @author kewen
 * @since 2026-12-07
 */
class EmailNotificationSchemaTest {

    @Test
    void schemaMatchesPluginIdAndKeepsPasswordSecret() throws Exception {
        try (InputStream input = getClass().getResourceAsStream(
                "/META-INF/notification-plugin/system_notify_email/schema.json")) {
            assertThat(input).isNotNull();
            JsonNode root = new ObjectMapper().readTree(input);

            assertThat(root.get("pluginId").asString()).isEqualTo("system_notify_email");

            JsonNode password = null;
            for (JsonNode field : root.get("fields")) {
                if ("smtpPassword".equals(field.get("key").asString())) {
                    password = field;
                }
            }
            assertThat(password).isNotNull();
            assertThat(password.get("secret").asBoolean()).isTrue();
            assertThat(password.has("default")).isFalse();
        }
    }
}
