package com.cu.sso.server.notification;

import com.cu.sso.notification.core.DefaultNotificationPluginRegistry;
import com.cu.sso.notification.core.NotificationPlugin;
import com.cu.sso.notification.core.SystemNotificationPlugin;
import com.cu.sso.notification.core.UserNotificationPlugin;
import com.cu.sso.notification.core.model.NotificationErrorCode;
import com.cu.sso.notification.core.model.NotificationPluginException;
import com.cu.sso.notification.core.model.NotificationPluginInstanceView;
import com.cu.sso.notification.core.model.SystemNotificationMessage;
import com.cu.sso.notification.core.model.UserNotificationMessage;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.exception.ErrorCode;
import com.cu.sso.server.model.NotificationPluginInstance;
import com.cu.sso.server.repository.NotificationPluginInstanceRepository;
import com.cu.sso.server.repository.NotificationSettingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * 验证用户/系统通知的插件解析、默认源、系统收件人、错误映射、测试发送和事务边界。
 *
 * @author kewen
 * @since 2026-12-07
 */
class NotificationServiceTest {

    private InMemoryInstanceRepository instanceRepository;

    private InMemorySettingRepository settingRepository;

    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void setUp() {
        instanceRepository = new InMemoryInstanceRepository();
        settingRepository = new InMemorySettingRepository();
        transactionManager = new DataSourceTransactionManager(
                new DriverManagerDataSource("jdbc:sqlite::memory:"));
    }

    @Test
    void usesExplicitUserPluginEnabledInstance() {
        FakeUserPlugin plugin = new FakeUserPlugin("system_notify_email");
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));

        NotificationSendResult result = service(plugin).sendUser(new UserNotificationRequest(
                "system_notify_email",
                new UserNotificationMessage("user@example.com", "Title", "Body")));

        assertThat(result.notificationPluginId()).isEqualTo("system_notify_email");
        assertThat(result.notificationPluginInstanceId()).isEqualTo("email-primary");
        assertThat(plugin.lastInstance.getNotificationPluginInstanceId()).isEqualTo("email-primary");
        assertThat(plugin.lastMessage.content()).isEqualTo("Body");
    }

    @Test
    void usesDefaultUserPluginWhenPluginIdMissing() {
        FakeUserPlugin plugin = new FakeUserPlugin("system_notify_sms");
        instanceRepository.insert(instance("sms-mock", "system_notify_sms", true));
        settingRepository.saveDefaultUserNotificationPluginId("system_notify_sms");

        NotificationSendResult result = service(plugin).sendUser(new UserNotificationRequest(
                null,
                new UserNotificationMessage("13800000000", null, "Body")));

        assertThat(result.notificationPluginInstanceId()).isEqualTo("sms-mock");
        assertThat(plugin.lastMessage.recipient()).isEqualTo("13800000000");
    }

    @Test
    void usesDefaultSystemPluginAndConfiguredRecipient() {
        FakeSystemPlugin plugin = new FakeSystemPlugin("system_notify_email", true);
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));
        settingRepository.saveDefaultSystemNotificationPluginId("system_notify_email");
        settingRepository.saveDefaultSystemNotificationRecipient("admin@example.com");

        NotificationSendResult result = service(plugin).sendSystem(
                new SystemNotificationRequest(null, "Admin Login", "Body"));

        assertThat(result.notificationPluginInstanceId()).isEqualTo("email-primary");
        assertThat(plugin.lastMessage.recipient()).isEqualTo("admin@example.com");
        assertThat(plugin.lastMessage.title()).isEqualTo("Admin Login");
    }

    @Test
    void dualCapabilityPluginServesBothDefaultsWithSameInstance() {
        FakeDualPlugin plugin = new FakeDualPlugin("system_notify_email");
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));
        settingRepository.saveDefaultUserNotificationPluginId("system_notify_email");
        settingRepository.saveDefaultSystemNotificationPluginId("system_notify_email");
        settingRepository.saveDefaultSystemNotificationRecipient("admin@example.com");
        NotificationService service = service(plugin);

        NotificationSendResult userResult = service.sendUser(new UserNotificationRequest(
                null, new UserNotificationMessage("user@example.com", "Title", "Body")));
        NotificationSendResult systemResult = service.sendSystem(
                new SystemNotificationRequest(null, "Alert", "Body"));

        assertThat(userResult.notificationPluginInstanceId()).isEqualTo("email-primary");
        assertThat(systemResult.notificationPluginInstanceId()).isEqualTo("email-primary");
        assertThat(plugin.lastUserMessage.recipient()).isEqualTo("user@example.com");
        assertThat(plugin.lastSystemMessage.recipient()).isEqualTo("admin@example.com");
    }

    @Test
    void rejectsWhenUserDefaultIsNotConfigured() {
        BusinessException error = catchThrowableOfType(
                () -> service(new FakeUserPlugin("system_notify_email")).sendUser(
                        new UserNotificationRequest(null,
                                new UserNotificationMessage("user@example.com", "Title", "Body"))),
                BusinessException.class);

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_DEFAULT_NOT_CONFIGURED);
    }

    @Test
    void rejectsWhenSystemDefaultIsNotConfigured() {
        BusinessException error = catchThrowableOfType(
                () -> service(new FakeSystemPlugin("system_notify_email", true)).sendSystem(
                        new SystemNotificationRequest(null, "Title", "Body")),
                BusinessException.class);

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_DEFAULT_NOT_CONFIGURED);
    }

    @Test
    void rejectsUnknownPlugin() {
        BusinessException error = catchThrowableOfType(
                () -> service(new FakeUserPlugin("system_notify_email")).sendUser(
                        new UserNotificationRequest("system_notify_missing",
                                new UserNotificationMessage("user@example.com", "Title", "Body"))),
                BusinessException.class);

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_PLUGIN_NOT_FOUND);
    }

    @Test
    void rejectsWhenPluginHasNoEnabledInstance() {
        BusinessException error = catchThrowableOfType(
                () -> service(new FakeUserPlugin("system_notify_email")).sendUser(
                        new UserNotificationRequest("system_notify_email",
                                new UserNotificationMessage("user@example.com", "Title", "Body"))),
                BusinessException.class);

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_SOURCE_NOT_ENABLED);
    }

    @Test
    void rejectsUserSendForSystemOnlyPlugin() {
        FakeSystemPlugin plugin = new FakeSystemPlugin("notify_serverchan", false);
        instanceRepository.insert(instance("serverchan-primary", "notify_serverchan", true));

        BusinessException error = catchThrowableOfType(
                () -> service(plugin).sendUser(new UserNotificationRequest(
                        "notify_serverchan",
                        new UserNotificationMessage("user@example.com", "Title", "Body"))),
                BusinessException.class);

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED);
        assertThat(plugin.lastMessage).isNull();
    }

    @Test
    void rejectsSystemSendForUserOnlyPlugin() {
        FakeUserPlugin plugin = new FakeUserPlugin("system_notify_sms");
        instanceRepository.insert(instance("sms-mock", "system_notify_sms", true));

        BusinessException error = catchThrowableOfType(
                () -> service(plugin).sendSystem(new SystemNotificationRequest(
                        "system_notify_sms", "Title", "Body")),
                BusinessException.class);

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED);
        assertThat(plugin.lastMessage).isNull();
    }

    @Test
    void rejectsBlankUserRecipientBeforePluginCall() {
        FakeUserPlugin plugin = new FakeUserPlugin("system_notify_email");
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));

        BusinessException error = catchThrowableOfType(
                () -> service(plugin).sendUser(new UserNotificationRequest(
                        "system_notify_email",
                        new UserNotificationMessage(" ", "Title", "Body"))),
                BusinessException.class);

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.MISSING_PARAMS);
        assertThat(plugin.lastMessage).isNull();
    }

    @Test
    void rejectsBlankSystemTitleBeforePluginCall() {
        FakeSystemPlugin plugin = new FakeSystemPlugin("system_notify_email", true);
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));

        BusinessException error = catchThrowableOfType(
                () -> service(plugin).sendSystem(new SystemNotificationRequest(
                        "system_notify_email", " ", "Body")),
                BusinessException.class);

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.MISSING_PARAMS);
        assertThat(plugin.lastMessage).isNull();
    }

    @Test
    void rejectsSystemRecipientMissingWhenPluginRequiresIt() {
        FakeSystemPlugin plugin = new FakeSystemPlugin("system_notify_email", true);
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));
        settingRepository.saveDefaultSystemNotificationPluginId("system_notify_email");

        BusinessException error = catchThrowableOfType(
                () -> service(plugin).sendSystem(new SystemNotificationRequest(null, "Title", "Body")),
                BusinessException.class);

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_SYSTEM_RECIPIENT_NOT_CONFIGURED);
        assertThat(plugin.lastMessage).isNull();
    }

    @Test
    void allowsSystemPluginWithoutRecipient() {
        FakeSystemPlugin plugin = new FakeSystemPlugin("notify_serverchan", false);
        instanceRepository.insert(instance("serverchan-primary", "notify_serverchan", true));
        settingRepository.saveDefaultSystemNotificationPluginId("notify_serverchan");

        NotificationSendResult result = service(plugin).sendSystem(
                new SystemNotificationRequest(null, "Title", "Body"));

        assertThat(result.notificationPluginInstanceId()).isEqualTo("serverchan-primary");
        assertThat(plugin.lastMessage.recipient()).isNull();
    }

    @Test
    void mapsInvalidRecipientContractError() {
        FakeUserPlugin plugin = new FakeUserPlugin("system_notify_email");
        plugin.onSend = () -> {
            throw new NotificationPluginException(NotificationErrorCode.INVALID_RECIPIENT);
        };
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));

        BusinessException error = catchThrowableOfType(
                () -> service(plugin).sendUser(new UserNotificationRequest(
                        "system_notify_email",
                        new UserNotificationMessage("invalid", "Title", "Body"))),
                BusinessException.class);

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.INVALID_NOTIFICATION_RECIPIENT);
    }

    @Test
    void mapsSendFailureContractError() {
        FakeUserPlugin plugin = new FakeUserPlugin("system_notify_email");
        plugin.onSend = () -> {
            throw new NotificationPluginException(NotificationErrorCode.SEND_FAILED);
        };
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));

        BusinessException error = catchThrowableOfType(
                () -> service(plugin).sendUser(new UserNotificationRequest(
                        "system_notify_email",
                        new UserNotificationMessage("user@example.com", "Title", "Body"))),
                BusinessException.class);

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_SEND_FAILED);
    }

    @Test
    void mapsUnexpectedExceptionToSendFailure() {
        FakeUserPlugin plugin = new FakeUserPlugin("system_notify_email");
        plugin.onSend = () -> {
            throw new IllegalStateException("provider detail");
        };
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));

        BusinessException error = catchThrowableOfType(
                () -> service(plugin).sendUser(new UserNotificationRequest(
                        "system_notify_email",
                        new UserNotificationMessage("user@example.com", "Title", "Body"))),
                BusinessException.class);

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_SEND_FAILED);
        assertThat(error.getMessage()).doesNotContain("provider detail");
    }

    @Test
    void sendUserToInstanceAllowsDisabledInstanceAndKeepsState() {
        FakeUserPlugin plugin = new FakeUserPlugin("system_notify_email");
        instanceRepository.insert(instance("email-backup", "system_notify_email", false));

        NotificationSendResult result = service(plugin).sendUserToInstance(
                "email-backup",
                new UserNotificationMessage("user@example.com", "Title", "Body"));

        assertThat(result.notificationPluginInstanceId()).isEqualTo("email-backup");
        assertThat(instanceRepository.findByInstanceIdIncludingDisabled("email-backup"))
                .get()
                .extracting(NotificationPluginInstance::isEnabled)
                .isEqualTo(false);
    }

    @Test
    void sendSystemToInstanceUsesProvidedRecipient() {
        FakeSystemPlugin plugin = new FakeSystemPlugin("system_notify_email", true);
        instanceRepository.insert(instance("email-backup", "system_notify_email", false));

        NotificationSendResult result = service(plugin).sendSystemToInstance(
                "email-backup",
                new SystemNotificationMessage("ops@example.com", "Alert", "Body"));

        assertThat(result.notificationPluginInstanceId()).isEqualTo("email-backup");
        assertThat(plugin.lastMessage.recipient()).isEqualTo("ops@example.com");
    }

    @Test
    void sendSystemToInstanceRejectsMissingRequiredRecipient() {
        FakeSystemPlugin plugin = new FakeSystemPlugin("system_notify_email", true);
        instanceRepository.insert(instance("email-backup", "system_notify_email", false));

        BusinessException error = catchThrowableOfType(
                () -> service(plugin).sendSystemToInstance(
                        "email-backup",
                        new SystemNotificationMessage(" ", "Alert", "Body")),
                BusinessException.class);

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.MISSING_PARAMS);
        assertThat(plugin.lastMessage).isNull();
    }

    @Test
    void sendUserToInstanceRejectsMissingInstance() {
        BusinessException error = catchThrowableOfType(
                () -> service(new FakeUserPlugin("system_notify_email")).sendUserToInstance(
                        "missing",
                        new UserNotificationMessage("user@example.com", "Title", "Body")),
                BusinessException.class);

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_SOURCE_NOT_FOUND);
    }

    @Test
    void mapsPluginContractErrorCodesToHostCodes() {
        assertThat(NotificationService.resolveErrorCode(NotificationErrorCode.INVALID_CONFIG))
                .isEqualTo(ErrorCode.INVALID_NOTIFICATION_SOURCE_CONFIG);
        assertThat(NotificationService.resolveErrorCode(NotificationErrorCode.INVALID_RECIPIENT))
                .isEqualTo(ErrorCode.INVALID_NOTIFICATION_RECIPIENT);
        assertThat(NotificationService.resolveErrorCode(NotificationErrorCode.SEND_FAILED))
                .isEqualTo(ErrorCode.NOTIFICATION_SEND_FAILED);
    }

    @Test
    void suspendsCallerTransactionDuringUserSend() {
        FakeUserPlugin plugin = new FakeUserPlugin("system_notify_email");
        plugin.onSend = () -> assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));
        NotificationService service = service(plugin);

        TransactionTemplate outer = new TransactionTemplate(transactionManager);
        outer.executeWithoutResult(status -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            service.sendUser(new UserNotificationRequest(
                    "system_notify_email",
                    new UserNotificationMessage("user@example.com", "Title", "Body")));
        });
    }

    private NotificationService service(NotificationPlugin... plugins) {
        return new NotificationService(
                new DefaultNotificationPluginRegistry(List.of(plugins)),
                instanceRepository,
                settingRepository,
                transactionManager);
    }

    private NotificationPluginInstance instance(String instanceId, String pluginId, boolean enabled) {
        NotificationPluginInstance instance = new NotificationPluginInstance();
        instance.setNotificationPluginInstanceUuid(UUID.randomUUID().toString());
        instance.setNotificationPluginInstanceId(instanceId);
        instance.setNotificationPluginId(pluginId);
        instance.setName(instanceId);
        instance.setEnabled(enabled);
        instance.setNotificationPluginAttributes("{}");
        return instance;
    }

    /** 可变行为的用户通知插件测试替身。 */
    private static class FakeUserPlugin implements UserNotificationPlugin {

        private final String pluginId;

        private Runnable onSend = () -> {
        };

        private NotificationPluginInstanceView lastInstance;

        private UserNotificationMessage lastMessage;

        private FakeUserPlugin(String pluginId) {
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
        public void send(NotificationPluginInstanceView instance, UserNotificationMessage message) {
            this.lastInstance = instance;
            this.lastMessage = message;
            onSend.run();
        }
    }

    /** 可变行为的系统通知插件测试替身。 */
    private static final class FakeSystemPlugin implements SystemNotificationPlugin {

        private final String pluginId;

        private final boolean requiresRecipient;

        private Runnable onSend = () -> {
        };

        private NotificationPluginInstanceView lastInstance;

        private SystemNotificationMessage lastMessage;

        private FakeSystemPlugin(String pluginId, boolean requiresRecipient) {
            this.pluginId = pluginId;
            this.requiresRecipient = requiresRecipient;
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
        public boolean requiresSystemRecipient() {
            return requiresRecipient;
        }

        @Override
        public void send(NotificationPluginInstanceView instance, SystemNotificationMessage message) {
            this.lastInstance = instance;
            this.lastMessage = message;
            onSend.run();
        }
    }

    /** 同时实现两类能力的插件测试替身。 */
    private static final class FakeDualPlugin implements UserNotificationPlugin, SystemNotificationPlugin {

        private final String pluginId;

        private UserNotificationMessage lastUserMessage;

        private SystemNotificationMessage lastSystemMessage;

        private FakeDualPlugin(String pluginId) {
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
        public boolean requiresSystemRecipient() {
            return true;
        }

        @Override
        public void send(NotificationPluginInstanceView instance, UserNotificationMessage message) {
            this.lastUserMessage = message;
        }

        @Override
        public void send(NotificationPluginInstanceView instance, SystemNotificationMessage message) {
            this.lastSystemMessage = message;
        }
    }

    /** 内存实例仓储，覆盖服务层需要的查询与状态变更。 */
    private static final class InMemoryInstanceRepository implements NotificationPluginInstanceRepository {

        private final Map<String, NotificationPluginInstance> byInstanceId = new LinkedHashMap<>();

        @Override
        public List<NotificationPluginInstance> findAllIncludingDisabled() {
            return List.copyOf(byInstanceId.values());
        }

        @Override
        public Optional<NotificationPluginInstance> findByInstanceIdIncludingDisabled(
                String notificationPluginInstanceId) {
            return Optional.ofNullable(byInstanceId.get(notificationPluginInstanceId));
        }

        @Override
        public Optional<NotificationPluginInstance> findEnabledByPluginId(String notificationPluginId) {
            return byInstanceId.values().stream()
                    .filter(NotificationPluginInstance::isEnabled)
                    .filter(instance -> instance.getNotificationPluginId().equals(notificationPluginId))
                    .findFirst();
        }

        @Override
        public boolean existsByInstanceId(String notificationPluginInstanceId) {
            return byInstanceId.containsKey(notificationPluginInstanceId);
        }

        @Override
        public void insert(NotificationPluginInstance instance) {
            byInstanceId.put(instance.getNotificationPluginInstanceId(), instance);
        }

        @Override
        public void update(NotificationPluginInstance instance) {
            byInstanceId.put(instance.getNotificationPluginInstanceId(), instance);
        }

        @Override
        public void updateEnabled(String notificationPluginInstanceId, boolean enabled) {
            NotificationPluginInstance instance = byInstanceId.get(notificationPluginInstanceId);
            if (instance != null) {
                instance.setEnabled(enabled);
            }
        }

        @Override
        public void deleteByInstanceId(String notificationPluginInstanceId) {
            byInstanceId.remove(notificationPluginInstanceId);
        }
    }

    /** 内存设置仓储。 */
    private static final class InMemorySettingRepository implements NotificationSettingRepository {

        private String defaultUserPluginId;

        private String defaultSystemPluginId;

        private String defaultSystemRecipient;

        @Override
        public Optional<String> findDefaultUserNotificationPluginId() {
            return Optional.ofNullable(defaultUserPluginId);
        }

        @Override
        public void saveDefaultUserNotificationPluginId(String notificationPluginId) {
            this.defaultUserPluginId = notificationPluginId;
        }

        @Override
        public void clearDefaultUserNotificationPluginId() {
            this.defaultUserPluginId = null;
        }

        @Override
        public Optional<String> findDefaultSystemNotificationPluginId() {
            return Optional.ofNullable(defaultSystemPluginId);
        }

        @Override
        public void saveDefaultSystemNotificationPluginId(String notificationPluginId) {
            this.defaultSystemPluginId = notificationPluginId;
        }

        @Override
        public Optional<String> findDefaultSystemNotificationRecipient() {
            return Optional.ofNullable(defaultSystemRecipient);
        }

        @Override
        public void saveDefaultSystemNotificationRecipient(String recipient) {
            this.defaultSystemRecipient = recipient;
        }

        @Override
        public void clearDefaultSystemNotificationRecipient() {
            this.defaultSystemRecipient = null;
        }

        @Override
        public void clearSystemNotificationDefault() {
            this.defaultSystemPluginId = null;
            this.defaultSystemRecipient = null;
        }
    }
}
