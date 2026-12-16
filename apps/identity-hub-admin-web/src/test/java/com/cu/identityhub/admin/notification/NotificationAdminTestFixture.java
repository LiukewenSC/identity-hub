package com.cu.identityhub.admin.notification;

import com.cu.identityhub.plugin.notification.core.DefaultNotificationPluginRegistry;
import com.cu.identityhub.plugin.notification.core.NotificationPlugin;
import com.cu.identityhub.plugin.notification.core.NotificationPluginRegistry;
import com.cu.identityhub.plugin.notification.core.SystemNotificationPlugin;
import com.cu.identityhub.plugin.notification.core.UserNotificationPlugin;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginInstanceView;
import com.cu.identityhub.plugin.notification.core.model.SystemNotificationMessage;
import com.cu.identityhub.plugin.notification.core.model.UserNotificationMessage;
import com.cu.identityhub.plugin.notification.email.EmailNotificationConfig;
import com.cu.identityhub.plugin.notification.email.EmailNotificationPlugin;
import com.cu.identityhub.plugin.notification.email.EmailNotificationSender;
import com.cu.identityhub.plugin.notification.sms.PhoneNumberNormalizer;
import com.cu.identityhub.plugin.notification.sms.SmsNotificationConfig;
import com.cu.identityhub.plugin.notification.sms.SmsNotificationPlugin;
import com.cu.identityhub.plugin.notification.sms.SmsProviderSender;
import com.cu.identityhub.admin.notification.schema.NotificationPluginConfigSchemaCatalog;
import com.cu.identityhub.admin.pluginconfig.PluginConfigAttributesCodec;
import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import com.cu.identityhub.host.notification.internal.service.DefaultNotificationInstanceManagementService;
import com.cu.identityhub.host.notification.internal.service.DefaultNotificationService;
import com.cu.identityhub.host.notification.internal.service.DefaultNotificationSettingService;
import com.cu.identityhub.host.notification.service.NotificationService;
import com.cu.identityhub.test.support.MybatisTestSupport;
import com.cu.identityhub.host.notification.internal.repository.NotificationPluginInstanceRepository;
import com.cu.identityhub.host.notification.internal.repository.MybatisNotificationPluginInstanceRepository;
import com.cu.identityhub.host.notification.internal.repository.mybatis.mapper.NotificationPluginInstanceMapper;
import com.cu.identityhub.host.notification.internal.repository.NotificationSettingRepository;
import com.cu.identityhub.host.notification.internal.repository.MybatisNotificationSettingRepository;
import com.cu.identityhub.host.notification.internal.repository.mybatis.mapper.NotificationSettingMapper;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicLong;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 通知管理接口测试夹具：使用临时 MySQL 库、真实仓储和真实插件 schema，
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
        MybatisTestSupport.Context mybatis = MybatisTestSupport.mysql(
                NotificationPluginInstanceMapper.class, NotificationSettingMapper.class);
        NotificationPluginInstanceRepository instanceRepository =
                new MybatisNotificationPluginInstanceRepository(
                        mybatis.mapper(NotificationPluginInstanceMapper.class));
        AtomicLong settingIds = new AtomicLong(90001);
        NotificationSettingRepository settingRepository =
                new MybatisNotificationSettingRepository(
                        mybatis.mapper(NotificationSettingMapper.class),
                        entity -> settingIds.incrementAndGet());

        FakeEmailSender emailSender = new FakeEmailSender();
        FakeSmsSender smsSender = new FakeSmsSender();
        NotificationPluginRegistry registry = new DefaultNotificationPluginRegistry(List.of(
                new EmailNotificationPlugin(emailSender),
                new SmsNotificationPlugin(List.of(smsSender), new PhoneNumberNormalizer())));
        NotificationPluginConfigSchemaCatalog schemaCatalog =
                new NotificationPluginConfigSchemaCatalog(registry, MAPPER);
        PluginConfigAttributesCodec codec = new PluginConfigAttributesCodec(MAPPER);
        NotificationService notificationService = new DefaultNotificationService(
                registry, instanceRepository, settingRepository,
                new DataSourceTransactionManager(mybatis.dataSource()));
        NotificationSourceAdminService adminService = new NotificationSourceAdminService(
                new DefaultNotificationInstanceManagementService(instanceRepository),
                new DefaultNotificationSettingService(settingRepository, instanceRepository, registry),
                registry, schemaCatalog, codec, notificationService);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new NotificationSourceAdminController(adminService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        return new Context(mybatis.dataSource(), instanceRepository, settingRepository, registry,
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
            DataSource dataSource,
            NotificationPluginInstanceRepository instanceRepository,
            NotificationSettingRepository settingRepository,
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
