package com.cu.sso.server.admin.notification;

import com.cu.sso.notification.core.model.NotificationPluginErrors;
import com.cu.sso.notification.core.model.NotificationCategory;
import com.cu.sso.notification.core.model.UserNotificationMessage;
import com.cu.sso.server.admin.notification.dto.CreateNotificationSourceRequest;
import com.cu.sso.server.admin.notification.dto.SetDefaultSystemNotificationPluginRequest;
import com.cu.sso.server.admin.notification.dto.SetDefaultUserNotificationPluginRequest;
import com.cu.sso.server.admin.notification.dto.TestNotificationRequest;
import com.cu.sso.server.admin.notification.dto.UpdateNotificationSourceRequest;
import com.cu.sso.server.error.BusinessException;
import com.cu.sso.server.notification.domain.NotificationPluginInstance;
import com.cu.sso.server.notification.service.NotificationSendResult;
import com.cu.sso.server.notification.service.SystemNotificationRequest;
import com.cu.sso.server.notification.service.UserNotificationRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import com.cu.sso.server.error.CommonErrors;
import com.cu.sso.server.notification.error.NotificationSourceErrors;

/**
 * 验证通知源管理的创建即禁用、单启用、两个默认源、系统收件人、密钥和测试发送行为。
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
                NotificationSourceErrors.NOTIFICATION_SOURCE_ALREADY_EXISTS);
        assertCode(() -> context.adminService().create(new CreateNotificationSourceRequest(
                        "email-unknown", "system_notify_missing", "Unknown", Map.of())),
                NotificationSourceErrors.NOTIFICATION_PLUGIN_NOT_FOUND);
        assertCode(() -> context.adminService().create(new CreateNotificationSourceRequest(
                        "Email-Upper", "system_notify_email", "Name",
                        NotificationAdminTestFixture.emailConfig("secret"))),
                NotificationSourceErrors.INVALID_NOTIFICATION_SOURCE_ID);
    }

    @Test
    void enforcesOneEnabledInstancePerPlugin() {
        createEmail("email-primary", "Primary", "secret");
        createEmail("email-backup", "Backup", "secret");

        assertThat(context.adminService().setEnabled("email-primary", true).enabled()).isTrue();
        assertCode(() -> context.adminService().setEnabled("email-backup", true),
                NotificationSourceErrors.NOTIFICATION_SOURCE_ALREADY_ENABLED);
        assertThat(context.adminService().setEnabled("email-primary", true).enabled()).isTrue();

        assertThat(context.adminService().setEnabled("email-primary", false).enabled()).isFalse();
        assertThat(context.adminService().setEnabled("email-backup", true).enabled()).isTrue();
    }

    @Test
    void userDefaultFollowsEnabledInstanceAndRejectsWhenNone() {
        createEmail("email-primary", "Primary", "secret");
        createEmail("email-backup", "Backup", "secret");

        assertCode(() -> context.adminService().setDefaultUserPlugin(
                        new SetDefaultUserNotificationPluginRequest("system_notify_email")),
                NotificationSourceErrors.NOTIFICATION_SOURCE_NOT_ENABLED);

        context.adminService().setEnabled("email-primary", true);
        context.adminService().setDefaultUserPlugin(
                new SetDefaultUserNotificationPluginRequest("system_notify_email"));
        assertThat(context.adminService().getSettings().defaultUserNotificationPluginId())
                .isEqualTo("system_notify_email");

        context.adminService().setEnabled("email-primary", false);
        context.adminService().setEnabled("email-backup", true);
        NotificationSendResult result = context.notificationService().sendUser(
                new UserNotificationRequest(null,
                        new UserNotificationMessage("user@example.com", "Title", "Body")));
        assertThat(result.notificationPluginInstanceId()).isEqualTo("email-backup");
        assertThat(context.emailSender().lastMessage.recipient()).isEqualTo("user@example.com");

        context.adminService().setEnabled("email-backup", false);
        assertCode(() -> context.notificationService().sendUser(new UserNotificationRequest(null,
                        new UserNotificationMessage("user@example.com", "Title", "Body"))),
                NotificationSourceErrors.NOTIFICATION_SOURCE_NOT_ENABLED);
        assertThat(context.adminService().getSettings().defaultUserNotificationPluginId())
                .isEqualTo("system_notify_email");

        context.adminService().setDefaultUserPlugin(new SetDefaultUserNotificationPluginRequest(null));
        assertCode(() -> context.notificationService().sendUser(new UserNotificationRequest(null,
                        new UserNotificationMessage("user@example.com", "Title", "Body"))),
                NotificationSourceErrors.NOTIFICATION_DEFAULT_NOT_CONFIGURED);
    }

    @Test
    void systemDefaultRequiresRecipientAndUsesIt() {
        createEmail("email-primary", "Primary", "secret");
        context.adminService().setEnabled("email-primary", true);

        assertCode(() -> context.adminService().setDefaultSystemPlugin(
                        new SetDefaultSystemNotificationPluginRequest("system_notify_email", null)),
                CommonErrors.MISSING_PARAMS);

        context.adminService().setDefaultSystemPlugin(
                new SetDefaultSystemNotificationPluginRequest("system_notify_email", "admin@example.com"));
        assertThat(context.adminService().getSettings().defaultSystemNotificationPluginId())
                .isEqualTo("system_notify_email");
        assertThat(context.adminService().getSettings().defaultSystemNotificationRecipient())
                .isEqualTo("admin@example.com");

        NotificationSendResult result = context.notificationService().sendSystem(
                new SystemNotificationRequest(null, "Admin Login", "Body"));
        assertThat(result.notificationPluginInstanceId()).isEqualTo("email-primary");
        assertThat(context.emailSender().lastMessage.recipient()).isEqualTo("admin@example.com");

        context.adminService().setDefaultSystemPlugin(
                new SetDefaultSystemNotificationPluginRequest(null, null));
        assertThat(context.adminService().getSettings().defaultSystemNotificationPluginId()).isNull();
        assertThat(context.adminService().getSettings().defaultSystemNotificationRecipient()).isNull();
        assertCode(() -> context.notificationService().sendSystem(
                        new SystemNotificationRequest(null, "Admin Login", "Body")),
                NotificationSourceErrors.NOTIFICATION_DEFAULT_NOT_CONFIGURED);
    }

    @Test
    void defaultsAreIndependentAndCanPointToSamePlugin() {
        createEmail("email-primary", "Primary", "secret");
        context.adminService().setEnabled("email-primary", true);
        context.adminService().setDefaultUserPlugin(
                new SetDefaultUserNotificationPluginRequest("system_notify_email"));
        context.adminService().setDefaultSystemPlugin(
                new SetDefaultSystemNotificationPluginRequest("system_notify_email", "admin@example.com"));

        assertThat(context.adminService().getSettings().defaultUserNotificationPluginId())
                .isEqualTo("system_notify_email");
        assertThat(context.adminService().getSettings().defaultSystemNotificationPluginId())
                .isEqualTo("system_notify_email");

        context.adminService().setDefaultUserPlugin(new SetDefaultUserNotificationPluginRequest(null));
        assertThat(context.adminService().getSettings().defaultUserNotificationPluginId()).isNull();
        assertThat(context.adminService().getSettings().defaultSystemNotificationPluginId())
                .isEqualTo("system_notify_email");
    }

    @Test
    void rejectsSystemDefaultForUserOnlyPlugin() {
        createSms("sms-mock", "SMS Mock");
        context.adminService().setEnabled("sms-mock", true);

        assertCode(() -> context.adminService().setDefaultSystemPlugin(
                        new SetDefaultSystemNotificationPluginRequest("system_notify_sms", null)),
                NotificationSourceErrors.NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED);
    }

    @Test
    void systemDefaultWithoutRecipientClearsOldRecipient() {
        createEmail("email-primary", "Primary", "secret");
        context.adminService().setEnabled("email-primary", true);
        context.adminService().setDefaultSystemPlugin(
                new SetDefaultSystemNotificationPluginRequest("system_notify_email", "admin@example.com"));
        assertThat(context.adminService().getSettings().defaultSystemNotificationRecipient())
                .isEqualTo("admin@example.com");

        // 固定目的地系统插件不需要收件人；切换默认源后旧收件人必须清除。
        context.registry().register(new NotificationAdminTestFixture.TestSystemPlugin("notify_serverchan"));
        insertEnabledInstance("serverchan-primary", "notify_serverchan");

        context.adminService().setDefaultSystemPlugin(
                new SetDefaultSystemNotificationPluginRequest("notify_serverchan", null));

        assertThat(context.adminService().getSettings().defaultSystemNotificationPluginId())
                .isEqualTo("notify_serverchan");
        assertThat(context.adminService().getSettings().defaultSystemNotificationRecipient()).isNull();
    }

    @Test
    void rejectsDefaultForUnknownPlugin() {
        assertCode(() -> context.adminService().setDefaultUserPlugin(
                        new SetDefaultUserNotificationPluginRequest("system_notify_missing")),
                NotificationSourceErrors.NOTIFICATION_PLUGIN_NOT_FOUND);
    }

    @Test
    void testSendAllowsDisabledSmsAndKeepsState() {
        createSms("sms-mock", "SMS Mock");

        NotificationSendResult result = context.adminService().testSend("sms-mock",
                new TestNotificationRequest(null, "+86 138 0000 0000", null, "Body"));

        assertThat(result.notificationPluginInstanceId()).isEqualTo("sms-mock");
        assertThat(context.smsSender().lastPhone).isEqualTo("13800000000");
        assertThat(context.smsSender().lastContent).isEqualTo("Body");
        assertThat(context.instanceRepository()
                .findByInstanceIdIncludingDisabled("sms-mock").orElseThrow().isEnabled()).isFalse();
    }

    @Test
    void testSendDualCapabilityPluginRequiresCategoryAndSupportsBothModes() {
        createEmail("email-primary", "Primary", "secret");

        assertCode(() -> context.adminService().testSend("email-primary",
                        new TestNotificationRequest(null, "user@example.com", "Title", "Body")),
                CommonErrors.MISSING_PARAMS);

        context.adminService().testSend("email-primary",
                new TestNotificationRequest(NotificationCategory.USER,
                        "user@example.com", "Title", "Body"));
        assertThat(context.emailSender().lastMessage.recipient()).isEqualTo("user@example.com");

        context.adminService().testSend("email-primary",
                new TestNotificationRequest(NotificationCategory.SYSTEM,
                        "admin@example.com", "System Alert", "Body"));
        assertThat(context.emailSender().lastMessage.recipient()).isEqualTo("admin@example.com");
        assertThat(context.emailSender().lastMessage.title()).isEqualTo("System Alert");
    }

    @Test
    void testSendRejectsUnsupportedCategory() {
        createSms("sms-mock", "SMS Mock");

        assertCode(() -> context.adminService().testSend("sms-mock",
                        new TestNotificationRequest(NotificationCategory.SYSTEM,
                                "13800000000", "Title", "Body")),
                NotificationSourceErrors.NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED);
    }

    @Test
    void rejectsInvalidSmsRecipientDuringTestSend() {
        createSms("sms-mock", "SMS Mock");

        assertCode(() -> context.adminService().testSend("sms-mock",
                        new TestNotificationRequest(null, "12345", null, "Body")),
                NotificationPluginErrors.INVALID_RECIPIENT);
    }

    @Test
    void testSendRejectsUnknownInstance() {
        assertCode(() -> context.adminService().testSend("missing",
                        new TestNotificationRequest(null, "user@example.com", "Title", "Body")),
                NotificationSourceErrors.NOTIFICATION_SOURCE_NOT_FOUND);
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
        assertThat(instanceIdError.getCode())
                .isEqualTo(NotificationPluginErrors.INVALID_CONFIG.code());
        assertThat(instanceIdError.getMessage()).contains("IMMUTABLE");

        BusinessException pluginIdError = catchThrowableOfType(
                () -> context.adminService().update("email-primary",
                        new UpdateNotificationSourceRequest(null, "system_notify_sms", null, Map.of())),
                BusinessException.class);
        assertThat(pluginIdError.getCode())
                .isEqualTo(NotificationPluginErrors.INVALID_CONFIG.code());
        assertThat(pluginIdError.getMessage()).contains("IMMUTABLE");
    }

    @Test
    void deletesSourceAndKeepsDefaultDangling() {
        createEmail("email-primary", "Primary", "secret");
        context.adminService().setEnabled("email-primary", true);
        context.adminService().setDefaultUserPlugin(
                new SetDefaultUserNotificationPluginRequest("system_notify_email"));

        context.adminService().delete("email-primary");

        assertThat(context.adminService().listSources()).isEmpty();
        assertThat(context.adminService().getSettings().defaultUserNotificationPluginId())
                .isEqualTo("system_notify_email");
        assertCode(() -> context.notificationService().sendUser(new UserNotificationRequest(null,
                        new UserNotificationMessage("user@example.com", "Title", "Body"))),
                NotificationSourceErrors.NOTIFICATION_SOURCE_NOT_ENABLED);
    }

    private com.cu.sso.server.admin.notification.dto.NotificationSourceDetail createEmail(
            String instanceId, String name, String password) {
        return context.adminService().create(new CreateNotificationSourceRequest(
                instanceId, "system_notify_email", name,
                NotificationAdminTestFixture.emailConfig(password)));
    }

    private void createSms(String instanceId, String name) {
        context.adminService().create(new CreateNotificationSourceRequest(
                instanceId, "system_notify_sms", name,
                NotificationAdminTestFixture.smsConfig()));
    }

    private void insertEnabledInstance(String instanceId, String pluginId) {
        NotificationPluginInstance instance = new NotificationPluginInstance();
        instance.setNotificationPluginInstanceUuid(UUID.randomUUID().toString());
        instance.setNotificationPluginInstanceId(instanceId);
        instance.setNotificationPluginId(pluginId);
        instance.setName(instanceId);
        instance.setEnabled(true);
        instance.setNotificationPluginAttributes("{}");
        context.instanceRepository().insert(instance);
    }

    private void assertCode(Runnable action, com.cu.sso.core.exception.ErrorDefinition expected) {
        com.cu.sso.core.exception.IdentityHubException error =
                catchThrowableOfType(action::run, com.cu.sso.core.exception.IdentityHubException.class);
        assertThat(error.getCode()).isEqualTo(expected.code());
    }
}
