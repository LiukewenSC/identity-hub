package com.cu.identityhub.admin.notification.schema;

import com.cu.identityhub.plugin.notification.core.DefaultNotificationPluginRegistry;
import com.cu.identityhub.plugin.notification.core.NotificationPluginRegistry;
import com.cu.identityhub.admin.notification.NotificationAdminTestFixture;
import com.cu.identityhub.admin.pluginconfig.PluginConfigSchemaStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证通知插件 schema 目录能加载内置插件，并标记缺失和非法 schema。
 *
 * @author kewen
 * @since 2026-12-07
 */
class NotificationPluginConfigSchemaCatalogTest {

    @TempDir
    Path tempDir;

    @Test
    void loadsBuiltInEmailAndSmsSchemas() throws Exception {
        NotificationAdminTestFixture.Context context = NotificationAdminTestFixture.context(tempDir);

        assertThat(context.schemaCatalog().find("system_notify_email").status())
                .isEqualTo(PluginConfigSchemaStatus.OK);
        assertThat(context.schemaCatalog().find("system_notify_email").schema().pluginId())
                .isEqualTo("system_notify_email");
        assertThat(context.schemaCatalog().find("system_notify_sms").status())
                .isEqualTo(PluginConfigSchemaStatus.OK);
        assertThat(context.schemaCatalog().find("system_notify_sms").schema().pluginId())
                .isEqualTo("system_notify_sms");
    }

    @Test
    void marksMissingAndInvalidSchemasWithoutFailingOthers() {
        NotificationPluginRegistry registry = new DefaultNotificationPluginRegistry(List.of(
                new NotificationAdminTestFixture.TestPlugin("system_notify_missing",
                        "META-INF/notification-plugin/system_notify_missing/schema.json"),
                new NotificationAdminTestFixture.TestPlugin("system_notify_invalid",
                        "META-INF/notification-plugin/system_notify_invalid/schema.json")));
        NotificationPluginConfigSchemaCatalog catalog = new NotificationPluginConfigSchemaCatalog(
                registry, NotificationAdminTestFixture.MAPPER);

        assertThat(catalog.find("system_notify_missing").status())
                .isEqualTo(PluginConfigSchemaStatus.MISSING);
        assertThat(catalog.find("system_notify_invalid").status())
                .isEqualTo(PluginConfigSchemaStatus.INVALID);
        assertThat(catalog.find("not_registered").status())
                .isEqualTo(PluginConfigSchemaStatus.MISSING);
    }
}
