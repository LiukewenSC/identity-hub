package com.cu.identityhub.host.notification.service;

import com.cu.identityhub.plugin.notification.core.model.NotificationPluginErrors;
import com.cu.identityhub.plugin.notification.core.DefaultNotificationPluginRegistry;
import com.cu.identityhub.plugin.notification.core.NotificationPlugin;
import com.cu.identityhub.plugin.notification.core.SystemNotificationPlugin;
import com.cu.identityhub.plugin.notification.core.UserNotificationPlugin;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginInstanceView;
import com.cu.identityhub.plugin.notification.core.model.SystemNotificationMessage;
import com.cu.identityhub.plugin.notification.core.model.UserNotificationMessage;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.notification.domain.NotificationPluginInstanceBo;
import com.cu.identityhub.host.notification.internal.repository.NotificationPluginInstanceRepository;
import com.cu.identityhub.host.notification.internal.repository.NotificationSettingRepository;
import com.cu.identityhub.host.notification.internal.service.DefaultNotificationService;
import com.cu.identityhub.test.support.MySqlTestSchema;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.host.notification.error.NotificationSourceErrors;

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
                MySqlTestSchema.create().dataSource());
    }

    @Test
    void usesExplicitUserPluginEnabledInstance() {
        FakeUserPlugin plugin = new FakeUserPlugin("system_notify_email");
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));

        NotificationSendResult result = service(plugin).sendUser(new UserNotificationCommand(
                "system_notify_email",
                new UserNotificationMessage("user@example.com", "Title", "Body")));

        assertThat(result.notificationPluginId()).isEqualTo("system_notify_email");
        assertThat(result.notificationPluginInstanceId()).isEqualTo("email-primary");
        assertThat(plugin.lastInstance.notificationPluginInstanceId()).isEqualTo("email-primary");
        assertThat(plugin.lastMessage.content()).isEqualTo("Body");
    }

    @Test
    void usesDefaultUserPluginWhenPluginIdMissing() {
        FakeUserPlugin plugin = new FakeUserPlugin("system_notify_sms");
        instanceRepository.insert(instance("sms-mock", "system_notify_sms", true));
        settingRepository.saveDefaultUserNotificationPluginId("system_notify_sms");

        NotificationSendResult result = service(plugin).sendUser(new UserNotificationCommand(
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
                new SystemNotificationCommand(null, "Admin Login", "Body"));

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

        NotificationSendResult userResult = service.sendUser(new UserNotificationCommand(
                null, new UserNotificationMessage("user@example.com", "Title", "Body")));
        NotificationSendResult systemResult = service.sendSystem(
                new SystemNotificationCommand(null, "Alert", "Body"));

        assertThat(userResult.notificationPluginInstanceId()).isEqualTo("email-primary");
        assertThat(systemResult.notificationPluginInstanceId()).isEqualTo("email-primary");
        assertThat(plugin.lastUserMessage.recipient()).isEqualTo("user@example.com");
        assertThat(plugin.lastSystemMessage.recipient()).isEqualTo("admin@example.com");
    }

    @Test
    void rejectsWhenUserDefaultIsNotConfigured() {
        BusinessException error = catchThrowableOfType(
                () -> service(new FakeUserPlugin("system_notify_email")).sendUser(
                        new UserNotificationCommand(null,
                                new UserNotificationMessage("user@example.com", "Title", "Body"))),
                BusinessException.class);

        assertThat(error.getCode()).isEqualTo(NotificationSourceErrors.NOTIFICATION_DEFAULT_NOT_CONFIGURED.code());
    }

    @Test
    void rejectsWhenSystemDefaultIsNotConfigured() {
        BusinessException error = catchThrowableOfType(
                () -> service(new FakeSystemPlugin("system_notify_email", true)).sendSystem(
                        new SystemNotificationCommand(null, "Title", "Body")),
                BusinessException.class);

        assertThat(error.getCode()).isEqualTo(NotificationSourceErrors.NOTIFICATION_DEFAULT_NOT_CONFIGURED.code());
    }

    @Test
    void rejectsUnknownPlugin() {
        BusinessException error = catchThrowableOfType(
                () -> service(new FakeUserPlugin("system_notify_email")).sendUser(
                        new UserNotificationCommand("system_notify_missing",
                                new UserNotificationMessage("user@example.com", "Title", "Body"))),
                BusinessException.class);

        assertThat(error.getCode()).isEqualTo(NotificationSourceErrors.NOTIFICATION_PLUGIN_NOT_FOUND.code());
    }

    @Test
    void rejectsWhenPluginHasNoEnabledInstance() {
        BusinessException error = catchThrowableOfType(
                () -> service(new FakeUserPlugin("system_notify_email")).sendUser(
                        new UserNotificationCommand("system_notify_email",
                                new UserNotificationMessage("user@example.com", "Title", "Body"))),
                BusinessException.class);

        assertThat(error.getCode()).isEqualTo(NotificationSourceErrors.NOTIFICATION_SOURCE_NOT_ENABLED.code());
    }

    @Test
    void rejectsUserSendForSystemOnlyPlugin() {
        FakeSystemPlugin plugin = new FakeSystemPlugin("notify_serverchan", false);
        instanceRepository.insert(instance("serverchan-primary", "notify_serverchan", true));

        BusinessException error = catchThrowableOfType(
                () -> service(plugin).sendUser(new UserNotificationCommand(
                        "notify_serverchan",
                        new UserNotificationMessage("user@example.com", "Title", "Body"))),
                BusinessException.class);

        assertThat(error.getCode()).isEqualTo(NotificationSourceErrors.NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED.code());
        assertThat(plugin.lastMessage).isNull();
    }

    @Test
    void rejectsSystemSendForUserOnlyPlugin() {
        FakeUserPlugin plugin = new FakeUserPlugin("system_notify_sms");
        instanceRepository.insert(instance("sms-mock", "system_notify_sms", true));

        BusinessException error = catchThrowableOfType(
                () -> service(plugin).sendSystem(new SystemNotificationCommand(
                        "system_notify_sms", "Title", "Body")),
                BusinessException.class);

        assertThat(error.getCode()).isEqualTo(NotificationSourceErrors.NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED.code());
        assertThat(plugin.lastMessage).isNull();
    }

    @Test
    void rejectsBlankUserRecipientBeforePluginCall() {
        FakeUserPlugin plugin = new FakeUserPlugin("system_notify_email");
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));

        BusinessException error = catchThrowableOfType(
                () -> service(plugin).sendUser(new UserNotificationCommand(
                        "system_notify_email",
                        new UserNotificationMessage(" ", "Title", "Body"))),
                BusinessException.class);

        assertThat(error.getCode()).isEqualTo(CommonErrors.MISSING_PARAMS.code());
        assertThat(plugin.lastMessage).isNull();
    }

    @Test
    void rejectsBlankSystemTitleBeforePluginCall() {
        FakeSystemPlugin plugin = new FakeSystemPlugin("system_notify_email", true);
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));

        BusinessException error = catchThrowableOfType(
                () -> service(plugin).sendSystem(new SystemNotificationCommand(
                        "system_notify_email", " ", "Body")),
                BusinessException.class);

        assertThat(error.getCode()).isEqualTo(CommonErrors.MISSING_PARAMS.code());
        assertThat(plugin.lastMessage).isNull();
    }

    @Test
    void rejectsSystemRecipientMissingWhenPluginRequiresIt() {
        FakeSystemPlugin plugin = new FakeSystemPlugin("system_notify_email", true);
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));
        settingRepository.saveDefaultSystemNotificationPluginId("system_notify_email");

        BusinessException error = catchThrowableOfType(
                () -> service(plugin).sendSystem(new SystemNotificationCommand(null, "Title", "Body")),
                BusinessException.class);

        assertThat(error.getCode()).isEqualTo(NotificationSourceErrors.NOTIFICATION_SYSTEM_RECIPIENT_NOT_CONFIGURED.code());
        assertThat(plugin.lastMessage).isNull();
    }

    @Test
    void allowsSystemPluginWithoutRecipient() {
        FakeSystemPlugin plugin = new FakeSystemPlugin("notify_serverchan", false);
        instanceRepository.insert(instance("serverchan-primary", "notify_serverchan", true));
        settingRepository.saveDefaultSystemNotificationPluginId("notify_serverchan");

        NotificationSendResult result = service(plugin).sendSystem(
                new SystemNotificationCommand(null, "Title", "Body"));

        assertThat(result.notificationPluginInstanceId()).isEqualTo("serverchan-primary");
        assertThat(plugin.lastMessage.recipient()).isNull();
    }

    @Test
    void mapsInvalidRecipientContractError() {
        FakeUserPlugin plugin = new FakeUserPlugin("system_notify_email");
        plugin.onSend = () -> {
            throw NotificationPluginException.invalidRecipient(NotificationPluginErrors.INVALID_RECIPIENT);
        };
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));

        NotificationPluginException error = catchThrowableOfType(
                () -> service(plugin).sendUser(new UserNotificationCommand(
                        "system_notify_email",
                        new UserNotificationMessage("invalid", "Title", "Body"))),
                NotificationPluginException.class);

        assertThat(error.getCode()).isEqualTo(NotificationPluginErrors.INVALID_RECIPIENT.code());
    }

    @Test
    void mapsSendFailureContractError() {
        FakeUserPlugin plugin = new FakeUserPlugin("system_notify_email");
        plugin.onSend = () -> {
            throw NotificationPluginException.sendFailed(NotificationPluginErrors.SEND_FAILED);
        };
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));

        NotificationPluginException error = catchThrowableOfType(
                () -> service(plugin).sendUser(new UserNotificationCommand(
                        "system_notify_email",
                        new UserNotificationMessage("user@example.com", "Title", "Body"))),
                NotificationPluginException.class);

        assertThat(error.getCode()).isEqualTo(NotificationPluginErrors.SEND_FAILED.code());
    }

    @Test
    void mapsUnexpectedExceptionToSendFailure() {
        FakeUserPlugin plugin = new FakeUserPlugin("system_notify_email");
        plugin.onSend = () -> {
            throw new IllegalStateException("provider detail");
        };
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));

        NotificationPluginException error = catchThrowableOfType(
                () -> service(plugin).sendUser(new UserNotificationCommand(
                        "system_notify_email",
                        new UserNotificationMessage("user@example.com", "Title", "Body"))),
                NotificationPluginException.class);

        assertThat(error.getCode()).isEqualTo(NotificationPluginErrors.SEND_FAILED.code());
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
                .extracting(NotificationPluginInstanceBo::isEnabled)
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

        assertThat(error.getCode()).isEqualTo(CommonErrors.MISSING_PARAMS.code());
        assertThat(plugin.lastMessage).isNull();
    }

    @Test
    void sendUserToInstanceRejectsMissingInstance() {
        BusinessException error = catchThrowableOfType(
                () -> service(new FakeUserPlugin("system_notify_email")).sendUserToInstance(
                        "missing",
                        new UserNotificationMessage("user@example.com", "Title", "Body")),
                BusinessException.class);

        assertThat(error.getCode()).isEqualTo(NotificationSourceErrors.NOTIFICATION_SOURCE_NOT_FOUND.code());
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
            service.sendUser(new UserNotificationCommand(
                    "system_notify_email",
                    new UserNotificationMessage("user@example.com", "Title", "Body")));
        });
    }

    private NotificationService service(NotificationPlugin... plugins) {
        return new DefaultNotificationService(
                new DefaultNotificationPluginRegistry(List.of(plugins)),
                instanceRepository,
                settingRepository,
                transactionManager);
    }

    private NotificationPluginInstanceBo instance(String instanceId, String pluginId, boolean enabled) {
        NotificationPluginInstanceBo instance = new NotificationPluginInstanceBo();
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

        private final Map<String, NotificationPluginInstanceBo> byInstanceId = new LinkedHashMap<>();

        @Override
        public List<NotificationPluginInstanceBo> findAllIncludingDisabled() {
            return List.copyOf(byInstanceId.values());
        }

        @Override
        public Optional<NotificationPluginInstanceBo> findByInstanceIdIncludingDisabled(
                String notificationPluginInstanceId) {
            return Optional.ofNullable(byInstanceId.get(notificationPluginInstanceId));
        }

        @Override
        public Optional<NotificationPluginInstanceBo> findEnabledByPluginId(String notificationPluginId) {
            return byInstanceId.values().stream()
                    .filter(NotificationPluginInstanceBo::isEnabled)
                    .filter(instance -> instance.getNotificationPluginId().equals(notificationPluginId))
                    .findFirst();
        }

        @Override
        public boolean existsByInstanceId(String notificationPluginInstanceId) {
            return byInstanceId.containsKey(notificationPluginInstanceId);
        }

        @Override
        public void insert(NotificationPluginInstanceBo instance) {
            byInstanceId.put(instance.getNotificationPluginInstanceId(), instance);
        }

        @Override
        public void update(NotificationPluginInstanceBo instance) {
            byInstanceId.put(instance.getNotificationPluginInstanceId(), instance);
        }

        @Override
        public void updateEnabled(String notificationPluginInstanceId, boolean enabled) {
            NotificationPluginInstanceBo instance = byInstanceId.get(notificationPluginInstanceId);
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
