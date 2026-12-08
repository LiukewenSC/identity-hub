package com.cu.sso.server.admin.notification;

import com.cu.sso.notification.core.DefaultNotificationPluginRegistry;
import com.cu.sso.notification.core.NotificationPlugin;
import com.cu.sso.notification.core.NotificationPluginRegistry;
import com.cu.sso.notification.core.SystemNotificationPlugin;
import com.cu.sso.notification.core.UserNotificationPlugin;
import com.cu.sso.notification.core.model.NotificationPluginInstanceView;
import com.cu.sso.notification.core.model.SystemNotificationMessage;
import com.cu.sso.notification.core.model.UserNotificationMessage;
import com.cu.sso.notification.email.EmailNotificationConfig;
import com.cu.sso.notification.email.EmailNotificationPlugin;
import com.cu.sso.notification.email.EmailNotificationSender;
import com.cu.sso.notification.sms.PhoneNumberNormalizer;
import com.cu.sso.notification.sms.SmsNotificationConfig;
import com.cu.sso.notification.sms.SmsNotificationPlugin;
import com.cu.sso.notification.sms.SmsProviderSender;
import com.cu.sso.server.admin.notification.schema.NotificationPluginConfigSchemaCatalog;
import com.cu.sso.server.admin.pluginconfig.PluginConfigAttributesCodec;
import com.cu.sso.server.controller.GlobalExceptionHandler;
import com.cu.sso.server.notification.NotificationService;
import com.cu.sso.server.repository.impl.JdbcNotificationPluginInstanceRepository;
import com.cu.sso.server.repository.impl.JdbcNotificationSettingRepository;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 通知管理接口测试夹具：使用临时 SQLite 库、真实仓储和真实插件 schema，
 * 发送器替换为记录替身，避免测试依赖外部 SMTP 或短信网络。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class NotificationAdminTestFixture {

    public static final ObjectMapper MAPPER = new ObjectMapper();

    private NotificationAdminTestFixture() {
    }

    public static Context context(Path tempDir) throws Exception {
        Path database = Files.createTempFile(tempDir, "notification-admin", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        new ResourceDatabasePopulator(new ClassPathResource("db/schema.sql")).execute(dataSource);
        JdbcClient jdbcClient = JdbcClient.create(dataSource);

        JdbcNotificationPluginInstanceRepository instanceRepository =
                new JdbcNotificationPluginInstanceRepository(jdbcClient);
        JdbcNotificationSettingRepository settingRepository =
                new JdbcNotificationSettingRepository(jdbcClient);

        FakeEmailSender emailSender = new FakeEmailSender();
        FakeSmsSender smsSender = new FakeSmsSender();
        NotificationPluginRegistry registry = new DefaultNotificationPluginRegistry(List.of(
                new EmailNotificationPlugin(emailSender),
                new SmsNotificationPlugin(List.of(smsSender), new PhoneNumberNormalizer())));
        NotificationPluginConfigSchemaCatalog schemaCatalog =
                new NotificationPluginConfigSchemaCatalog(registry, MAPPER);
        PluginConfigAttributesCodec codec = new PluginConfigAttributesCodec(MAPPER);
        NotificationService notificationService = new NotificationService(
                registry, instanceRepository, settingRepository,
                new DataSourceTransactionManager(dataSource));
        NotificationSourceAdminService adminService = new NotificationSourceAdminService(
                instanceRepository, settingRepository, registry, schemaCatalog, codec, notificationService);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new NotificationSourceAdminController(adminService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        return new Context(dataSource, instanceRepository, settingRepository, registry,
                schemaCatalog, adminService, notificationService, emailSender, smsSender, mvc);
    }

    static String createEmailBody(String instanceId, String name, String password) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("notificationPluginInstanceId", instanceId);
        body.put("notificationPluginId", "system_notify_email");
        body.put("name", name);
        body.put("configValues", emailConfig(password));
        return MAPPER.writeValueAsString(body);
    }

    static String createSmsBody(String instanceId, String name) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("notificationPluginInstanceId", instanceId);
        body.put("notificationPluginId", "system_notify_sms");
        body.put("name", name);
        body.put("configValues", smsConfig());
        return MAPPER.writeValueAsString(body);
    }

    static Map<String, Object> emailConfig(String password) {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("smtpHost", "smtp.example.com");
        config.put("smtpPort", 587);
        config.put("smtpStarttls", true);
        config.put("smtpUsername", "noreply@example.com");
        config.put("smtpPassword", password);
        config.put("fromAddress", "noreply@example.com");
        config.put("fromName", "Identity Hub");
        return config;
    }

    static Map<String, Object> emailConfigWithoutPassword() {
        Map<String, Object> config = emailConfig("unused");
        config.remove("smtpPassword");
        return config;
    }

    static Map<String, Object> smsConfig() {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("provider", "mock");
        config.put("phoneRegion", "CN");
        return config;
    }

    static String json(Object value) throws Exception {
        return MAPPER.writeValueAsString(value);
    }

    /** 一次测试所需的完整上下文。 */
    public record Context(
            DriverManagerDataSource dataSource,
            JdbcNotificationPluginInstanceRepository instanceRepository,
            JdbcNotificationSettingRepository settingRepository,
            NotificationPluginRegistry registry,
            NotificationPluginConfigSchemaCatalog schemaCatalog,
            NotificationSourceAdminService adminService,
            NotificationService notificationService,
            FakeEmailSender emailSender,
            FakeSmsSender smsSender,
            MockMvc mvc) {
    }

    /** 记录最后一次邮件发送的替身。 */
    public static final class FakeEmailSender implements EmailNotificationSender {

        EmailNotificationConfig lastConfig;

        UserNotificationMessage lastMessage;

        @Override
        public void send(EmailNotificationConfig config, UserNotificationMessage message) {
            this.lastConfig = config;
            this.lastMessage = message;
        }
    }

    /** 记录最后一次短信发送的替身。 */
    public static final class FakeSmsSender implements SmsProviderSender {

        String lastPhone;

        String lastContent;

        @Override
        public String provider() {
            return "mock";
        }

        @Override
        public void send(SmsNotificationConfig config, String phone, String content) {
            this.lastPhone = phone;
            this.lastContent = content;
        }
    }

    /** 用于 schema 缺失/非法场景的最小插件。 */
    public static final class TestPlugin implements UserNotificationPlugin {
        private final String pluginId;

        private final String schemaLocation;

        public TestPlugin(String pluginId, String schemaLocation) {
            this.pluginId = pluginId;
            this.schemaLocation = schemaLocation;
        }

        @Override
        public String notificationPluginId() {
            return pluginId;
        }

        @Override
        public String displayName() {
            return pluginId;
        }

        @Override
        public String configSchemaLocation() {
            return schemaLocation;
        }

        @Override
        public void send(NotificationPluginInstanceView instance, UserNotificationMessage message) {
            // schema catalog 测试不执行发送。
        }
    }

    /** 固定目的地系统通知插件测试替身，用于验证不需要系统收件人的默认源。 */
    public static final class TestSystemPlugin implements SystemNotificationPlugin {

        private final String pluginId;

        public TestSystemPlugin(String pluginId) {
            this.pluginId = pluginId;
        }

        @Override
        public String notificationPluginId() {
            return pluginId;
        }

        @Override
        public String displayName() {
            return pluginId;
        }

        @Override
        public void send(NotificationPluginInstanceView instance, SystemNotificationMessage message) {
            // 默认源测试不执行发送。
        }
    }
}
