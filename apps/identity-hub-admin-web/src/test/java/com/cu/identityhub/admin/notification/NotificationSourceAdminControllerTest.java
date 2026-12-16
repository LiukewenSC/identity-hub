package com.cu.identityhub.admin.notification;

import com.cu.identityhub.kernel.internalclient.InternalAppEnd;
import com.cu.identityhub.kernel.internalclient.InternalAppLoginClient;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import com.cu.identityhub.admin.security.AdminSessionFilter;
import jakarta.servlet.http.Cookie;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import com.cu.identityhub.kernel.web.filter.FilterTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.file.Path;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证通知源管理 HTTP 契约、单启用冲突、默认插件、测试发送和管理登录会话保护。
 *
 * @author kewen
 * @since 2026-12-07
 */
class NotificationSourceAdminControllerTest {

    private static final String BASE = "/api/admin/v1";

    @TempDir
    Path tempDir;

    private NotificationAdminTestFixture.Context context;

    @BeforeEach
    void setUp() throws Exception {
        context = NotificationAdminTestFixture.context(tempDir);
    }

    @Test
    void createsDisabledSourceAndListsWithoutConfigValues() throws Exception {
        context.mvc().perform(post(BASE + "/notification-sources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(NotificationAdminTestFixture.createEmailBody(
                                "email-primary", "Email Primary", "secret")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.notificationPluginInstanceId").value("email-primary"))
                .andExpect(jsonPath("$.data.enabled").value(false))
                .andExpect(jsonPath("$.data.configValues.smtpHost").value("smtp.example.com"))
                .andExpect(jsonPath("$.data.secretStates.smtpPassword").value(true));

        context.mvc().perform(get(BASE + "/notification-sources"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].notificationPluginInstanceId").value("email-primary"))
                .andExpect(jsonPath("$.data[0].enabled").value(false))
                .andExpect(jsonPath("$.data[0].configValues").doesNotExist());
    }

    @Test
    void listsPluginsWithSchemasAndEnabledInstance() throws Exception {
        context.mvc().perform(get(BASE + "/notification-plugins"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].notificationPluginId").value("system_notify_email"))
                .andExpect(jsonPath("$.data[0].schemaStatus").value("OK"))
                .andExpect(jsonPath("$.data[0].supportedCategories[0]").value("USER"))
                .andExpect(jsonPath("$.data[0].supportedCategories[1]").value("SYSTEM"))
                .andExpect(jsonPath("$.data[0].requiresSystemRecipient").value(true))
                .andExpect(jsonPath("$.data[0].defaultUserPlugin").value(false))
                .andExpect(jsonPath("$.data[0].defaultSystemPlugin").value(false))
                .andExpect(jsonPath("$.data[1].notificationPluginId").value("system_notify_sms"))
                .andExpect(jsonPath("$.data[1].supportedCategories.length()").value(1))
                .andExpect(jsonPath("$.data[1].supportedCategories[0]").value("USER"))
                .andExpect(jsonPath("$.data[1].requiresSystemRecipient").value(false));

        context.mvc().perform(post(BASE + "/notification-sources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(NotificationAdminTestFixture.createEmailBody(
                                "email-primary", "Email Primary", "secret")))
                .andExpect(status().isOk());
        context.mvc().perform(patch(BASE + "/notification-sources/email-primary/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isOk());

        context.mvc().perform(get(BASE + "/notification-plugins"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].enabledInstanceId").value("email-primary"))
                .andExpect(jsonPath("$.data[0].enabledInstanceName").value("Email Primary"));
    }

    @Test
    void rejectsSecondEnabledInstanceAndAllowsSwitchAfterDisable() throws Exception {
        createEmail("email-primary", "Primary");
        createEmail("email-backup", "Backup");

        context.mvc().perform(patch(BASE + "/notification-sources/email-primary/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(true));

        context.mvc().perform(patch(BASE + "/notification-sources/email-backup/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_SOURCE_ALREADY_ENABLED"));

        context.mvc().perform(patch(BASE + "/notification-sources/email-primary/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk());
        context.mvc().perform(patch(BASE + "/notification-sources/email-backup/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(true));
    }

    @Test
    void setsAndClearsUserAndSystemDefaults() throws Exception {
        createEmail("email-primary", "Primary");
        context.mvc().perform(patch(BASE + "/notification-sources/email-primary/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isOk());

        context.mvc().perform(put(BASE + "/notification-settings/default-user-plugin")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notificationPluginId\":\"system_notify_email\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.defaultUserNotificationPluginId").value("system_notify_email"))
                .andExpect(jsonPath("$.data.defaultSystemNotificationPluginId").doesNotExist());

        context.mvc().perform(put(BASE + "/notification-settings/default-system-plugin")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"notificationPluginId":"system_notify_email",
                                 "recipient":"admin@example.com"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.defaultSystemNotificationPluginId").value("system_notify_email"))
                .andExpect(jsonPath("$.data.defaultSystemNotificationRecipient").value("admin@example.com"));

        context.mvc().perform(get(BASE + "/notification-settings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.defaultUserNotificationPluginId").value("system_notify_email"))
                .andExpect(jsonPath("$.data.defaultSystemNotificationPluginId").value("system_notify_email"))
                .andExpect(jsonPath("$.data.defaultSystemNotificationRecipient").value("admin@example.com"));

        context.mvc().perform(put(BASE + "/notification-settings/default-user-plugin")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notificationPluginId\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.defaultUserNotificationPluginId").doesNotExist())
                .andExpect(jsonPath("$.data.defaultSystemNotificationPluginId").value("system_notify_email"));

        context.mvc().perform(put(BASE + "/notification-settings/default-system-plugin")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notificationPluginId\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.defaultSystemNotificationPluginId").doesNotExist())
                .andExpect(jsonPath("$.data.defaultSystemNotificationRecipient").doesNotExist());
    }

    @Test
    void rejectsSystemDefaultWithoutRequiredRecipient() throws Exception {
        createEmail("email-primary", "Primary");
        context.mvc().perform(patch(BASE + "/notification-sources/email-primary/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isOk());

        context.mvc().perform(put(BASE + "/notification-settings/default-system-plugin")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notificationPluginId\":\"system_notify_email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_PARAMS"));
    }

    @Test
    void testsSystemNotificationWithExplicitCategoryAndRecipient() throws Exception {
        createEmail("email-primary", "Primary");

        context.mvc().perform(post(BASE + "/notification-sources/email-primary/test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category":"SYSTEM","recipient":"admin@example.com",
                                 "title":"Alert","content":"Body"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.notificationPluginInstanceId").value("email-primary"));

        context.mvc().perform(post(BASE + "/notification-sources/email-primary/test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"recipient":"user@example.com","title":"Title","content":"Body"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_PARAMS"));
    }

    @Test
    void testsDisabledSmsSourceWithoutChangingState() throws Exception {
        context.mvc().perform(post(BASE + "/notification-sources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(NotificationAdminTestFixture.createSmsBody("sms-mock", "SMS Mock")))
                .andExpect(status().isOk());

        context.mvc().perform(post(BASE + "/notification-sources/sms-mock/test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"recipient":"+86 138 0000 0000","title":null,"content":"Body"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.notificationPluginId").value("system_notify_sms"))
                .andExpect(jsonPath("$.data.notificationPluginInstanceId").value("sms-mock"));

        context.mvc().perform(get(BASE + "/notification-sources/sms-mock"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));
    }

    @Test
    void returnsFieldErrorsForInvalidRequests() throws Exception {
        context.mvc().perform(post(BASE + "/notification-sources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"notificationPluginInstanceId":"email-primary",
                                 "notificationPluginId":"system_notify_missing","name":"Email",
                                 "configValues":{}}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_PLUGIN_NOT_FOUND"));

        context.mvc().perform(post(BASE + "/notification-sources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"notificationPluginInstanceId":"email-broken",
                                 "notificationPluginId":"system_notify_email","name":"Email",
                                 "configValues":{"smtpHost":"smtp.example.com"}}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_NOTIFICATION_SOURCE_CONFIG"));

        context.mvc().perform(post(BASE + "/notification-sources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"notificationPluginInstanceId":"Email-Upper",
                                 "notificationPluginId":"system_notify_email","name":"Email",
                                 "configValues":{}}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_NOTIFICATION_SOURCE_ID"));
    }

    @Test
    void rejectsDuplicateSourceAndIdentityChange() throws Exception {
        createEmail("email-primary", "Primary");

        context.mvc().perform(post(BASE + "/notification-sources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(NotificationAdminTestFixture.createEmailBody(
                                "email-primary", "Duplicate", "secret")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_SOURCE_ALREADY_EXISTS"));

        context.mvc().perform(put(BASE + "/notification-sources/email-primary")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"notificationPluginInstanceId":"other","name":"Updated","configValues":{}}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_NOTIFICATION_SOURCE_CONFIG"))
                // 响应只回公共消息，字段级 detail 只进服务端日志。
                .andExpect(jsonPath("$.message").value("Notification source configuration is invalid"));
    }

    @Test
    void deletesSource() throws Exception {
        createEmail("email-primary", "Primary");

        context.mvc().perform(delete(BASE + "/notification-sources/email-primary"))
                .andExpect(status().isOk());

        context.mvc().perform(get(BASE + "/notification-sources"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void requiresAdminSession() throws Exception {
        InternalAppLoginClient loginClient = mock(InternalAppLoginClient.class);
        InternalAppSession session = new InternalAppSession();
        session.setSub("E0001");
        when(loginClient.validateSession(eq(InternalAppEnd.ADMIN), anyString()))
                .thenAnswer(invocation -> "good-session".equals(invocation.getArgument(1))
                        ? Optional.of(session)
                        : Optional.empty());
        MockMvc secured = MockMvcBuilders
                .standaloneSetup(new NotificationSourceAdminController(context.adminService()))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(FilterTestSupport.bridge(), new AdminSessionFilter(loginClient))
                .build();

        secured.perform(get(BASE + "/notification-plugins"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ADMIN_SESSION_REQUIRED"));
        secured.perform(get(BASE + "/notification-plugins")
                        .cookie(new Cookie("ih_admin_session", "good-session")))
                .andExpect(status().isOk());
    }

    private void createEmail(String instanceId, String name) throws Exception {
        context.mvc().perform(post(BASE + "/notification-sources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(NotificationAdminTestFixture.createEmailBody(
                                instanceId, name, "secret")))
                .andExpect(status().isOk());
    }
}
