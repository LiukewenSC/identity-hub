package com.cu.sso.server.admin.notification;

import com.cu.sso.notification.core.model.NotificationMessage;
import com.cu.sso.server.admin.notification.dto.CreateNotificationSourceRequest;
import com.cu.sso.server.admin.notification.dto.SetDefaultNotificationPluginRequest;
import com.cu.sso.server.admin.notification.dto.TestNotificationRequest;
import com.cu.sso.server.admin.notification.dto.UpdateNotificationSourceRequest;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.exception.ErrorCode;
import com.cu.sso.server.notification.NotificationRequest;
import com.cu.sso.server.notification.NotificationSendResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * 验证通知源管理的创建即禁用、单启用、默认插件、密钥和测试发送行为。
 *
 * @author kewen
 * @since 2026-12-07
 */
class NotificationSourceAdminServiceTest {

    @TempDir
    Path tempDir;

    private NotificationAdminTestFixture.Context context;

    @BeforeEach
    void setUp() throws Exception {
        context = NotificationAdminTestFixture.context(tempDir);
    }

    @Test
    void createsSourceDisabledAndMasksSecret() throws Exception {
        var detail = createEmail("email-primary", "Email Primary", "old-secret");

        assertThat(detail.enabled()).isFalse();
        assertThat(((JsonNode) detail.configValues().get("smtpHost")).asString())
                .isEqualTo("smtp.example.com");
        assertThat(detail.secretStates()).containsEntry("smtpPassword", true);
        assertThat(NotificationAdminTestFixture.json(detail)).doesNotContain("old-secret");
        assertThat(context.instanceRepository()
                .findByInstanceIdIncludingDisabled("email-primary").orElseThrow().isEnabled()).isFalse();
    }

    @Test
    void rejectsDuplicateUnknownPluginAndInvalidId() {
        createEmail("email-primary", "Email Primary", "secret");

        assertCode(() -> createEmail("email-primary", "Duplicate", "secret"),
                ErrorCode.NOTIFICATION_SOURCE_ALREADY_EXISTS);
        assertCode(() -> context.adminService().create(new CreateNotificationSourceRequest(
                        "email-unknown", "system_notify_missing", "Unknown", Map.of())),
                ErrorCode.NOTIFICATION_PLUGIN_NOT_FOUND);
        assertCode(() -> context.adminService().create(new CreateNotificationSourceRequest(
                        "Email-Upper", "system_notify_email", "Name",
                        NotificationAdminTestFixture.emailConfig("secret"))),
                ErrorCode.INVALID_NOTIFICATION_SOURCE_ID);
    }

    @Test
    void enforcesOneEnabledInstancePerPlugin() {
        createEmail("email-primary", "Primary", "secret");
        createEmail("email-backup", "Backup", "secret");

        assertThat(context.adminService().setEnabled("email-primary", true).enabled()).isTrue();
        assertCode(() -> context.adminService().setEnabled("email-backup", true),
                ErrorCode.NOTIFICATION_SOURCE_ALREADY_ENABLED);
        assertThat(context.adminService().setEnabled("email-primary", true).enabled()).isTrue();

        assertThat(context.adminService().setEnabled("email-primary", false).enabled()).isFalse();
        assertThat(context.adminService().setEnabled("email-backup", true).enabled()).isTrue();
    }

    @Test
    void defaultPluginFollowsEnabledInstanceAndRejectsWhenNone() {
        createEmail("email-primary", "Primary", "secret");
        createEmail("email-backup", "Backup", "secret");

        assertCode(() -> context.adminService().setDefaultPlugin(
                        new SetDefaultNotificationPluginRequest("system_notify_email")),
                ErrorCode.NOTIFICATION_SOURCE_NOT_ENABLED);

        context.adminService().setEnabled("email-primary", true);
        context.adminService().setDefaultPlugin(
                new SetDefaultNotificationPluginRequest("system_notify_email"));
        assertThat(context.adminService().getSettings().defaultNotificationPluginId())
                .isEqualTo("system_notify_email");

        context.adminService().setEnabled("email-primary", false);
        context.adminService().setEnabled("email-backup", true);
        NotificationSendResult result = context.notificationService().send(
                new NotificationRequest(null,
                        new NotificationMessage("user@example.com", "Title", "Body")));
        assertThat(result.notificationPluginInstanceId()).isEqualTo("email-backup");
        assertThat(context.emailSender().lastMessage.recipient()).isEqualTo("user@example.com");

        context.adminService().setEnabled("email-backup", false);
        assertCode(() -> context.notificationService().send(new NotificationRequest(null,
                        new NotificationMessage("user@example.com", "Title", "Body"))),
                ErrorCode.NOTIFICATION_SOURCE_NOT_ENABLED);
        assertThat(context.adminService().getSettings().defaultNotificationPluginId())
                .isEqualTo("system_notify_email");

        context.adminService().setDefaultPlugin(new SetDefaultNotificationPluginRequest(null));
        assertCode(() -> context.notificationService().send(new NotificationRequest(null,
                        new NotificationMessage("user@example.com", "Title", "Body"))),
                ErrorCode.NOTIFICATION_DEFAULT_NOT_CONFIGURED);
    }

    @Test
    void rejectsDefaultForUnknownPlugin() {
        assertCode(() -> context.adminService().setDefaultPlugin(
                        new SetDefaultNotificationPluginRequest("system_notify_missing")),
                ErrorCode.NOTIFICATION_PLUGIN_NOT_FOUND);
    }

    @Test
    void testSendAllowsDisabledSmsAndKeepsState() {
        context.adminService().create(new CreateNotificationSourceRequest(
                "sms-mock", "system_notify_sms", "SMS Mock",
                NotificationAdminTestFixture.smsConfig()));

        NotificationSendResult result = context.adminService().testSend("sms-mock",
                new TestNotificationRequest("+86 138 0000 0000", null, "Body"));

        assertThat(result.notificationPluginInstanceId()).isEqualTo("sms-mock");
        assertThat(context.smsSender().lastPhone).isEqualTo("13800000000");
        assertThat(context.smsSender().lastContent).isEqualTo("Body");
        assertThat(context.instanceRepository()
                .findByInstanceIdIncludingDisabled("sms-mock").orElseThrow().isEnabled()).isFalse();
    }

    @Test
    void rejectsInvalidSmsRecipientDuringTestSend() {
        context.adminService().create(new CreateNotificationSourceRequest(
                "sms-mock", "system_notify_sms", "SMS Mock",
                NotificationAdminTestFixture.smsConfig()));

        assertCode(() -> context.adminService().testSend("sms-mock",
                        new TestNotificationRequest("12345", null, "Body")),
                ErrorCode.INVALID_NOTIFICATION_RECIPIENT);
    }

    @Test
    void testSendRejectsUnknownInstance() {
        assertCode(() -> context.adminService().testSend("missing",
                        new TestNotificationRequest("user@example.com", "Title", "Body")),
                ErrorCode.NOTIFICATION_SOURCE_NOT_FOUND);
    }

    @Test
    void keepsReplacesAndClearsSecret() {
        createEmail("email-primary", "Primary", "old-secret");

        context.adminService().update("email-primary",
                new UpdateNotificationSourceRequest(null, null, "Updated",
                        NotificationAdminTestFixture.emailConfigWithoutPassword()));
        assertThat(context.adminService().getSource("email-primary").secretStates())
                .containsEntry("smtpPassword", true);

        context.adminService().update("email-primary",
                new UpdateNotificationSourceRequest(null, null, "Updated",
                        NotificationAdminTestFixture.emailConfig("new-secret")));
        assertThat(context.adminService().getSource("email-primary").secretStates())
                .containsEntry("smtpPassword", true);

        Map<String, Object> clearSecret = new LinkedHashMap<>(
                NotificationAdminTestFixture.emailConfig(null));
        clearSecret.put("smtpUsername", null);
        context.adminService().update("email-primary",
                new UpdateNotificationSourceRequest(null, null, "Updated", clearSecret));
        assertThat(context.adminService().getSource("email-primary").secretStates())
                .containsEntry("smtpPassword", false);
    }

    @Test
    void rejectsIdentityChanges() {
        createEmail("email-primary", "Primary", "secret");

        BusinessException instanceIdError = catchThrowableOfType(
                () -> context.adminService().update("email-primary",
                        new UpdateNotificationSourceRequest("other", null, null, Map.of())),
                BusinessException.class);
        assertThat(instanceIdError.getErrorCode())
                .isEqualTo(ErrorCode.INVALID_NOTIFICATION_SOURCE_CONFIG);
        assertThat(instanceIdError.getMessage()).contains("IMMUTABLE");

        BusinessException pluginIdError = catchThrowableOfType(
                () -> context.adminService().update("email-primary",
                        new UpdateNotificationSourceRequest(null, "system_notify_sms", null, Map.of())),
                BusinessException.class);
        assertThat(pluginIdError.getErrorCode())
                .isEqualTo(ErrorCode.INVALID_NOTIFICATION_SOURCE_CONFIG);
        assertThat(pluginIdError.getMessage()).contains("IMMUTABLE");
    }

    @Test
    void deletesSourceAndKeepsDefaultDangling() {
        createEmail("email-primary", "Primary", "secret");
        context.adminService().setEnabled("email-primary", true);
        context.adminService().setDefaultPlugin(
                new SetDefaultNotificationPluginRequest("system_notify_email"));

        context.adminService().delete("email-primary");

        assertThat(context.adminService().listSources()).isEmpty();
        assertThat(context.adminService().getSettings().defaultNotificationPluginId())
                .isEqualTo("system_notify_email");
        assertCode(() -> context.notificationService().send(new NotificationRequest(null,
                        new NotificationMessage("user@example.com", "Title", "Body"))),
                ErrorCode.NOTIFICATION_SOURCE_NOT_ENABLED);
    }

    private com.cu.sso.server.admin.notification.dto.NotificationSourceDetail createEmail(
            String instanceId, String name, String password) {
        return context.adminService().create(new CreateNotificationSourceRequest(
                instanceId, "system_notify_email", name,
                NotificationAdminTestFixture.emailConfig(password)));
    }

    private void assertCode(Runnable action, ErrorCode expected) {
        BusinessException error = catchThrowableOfType(action::run, BusinessException.class);
        assertThat(error.getErrorCode()).isEqualTo(expected);
    }
}
