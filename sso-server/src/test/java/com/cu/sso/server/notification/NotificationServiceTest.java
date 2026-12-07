package com.cu.sso.server.notification;

import com.cu.sso.notification.core.DefaultNotificationPluginRegistry;
import com.cu.sso.notification.core.NotificationPlugin;
import com.cu.sso.notification.core.model.NotificationErrorCode;
import com.cu.sso.notification.core.model.NotificationMessage;
import com.cu.sso.notification.core.model.NotificationPluginException;
import com.cu.sso.notification.core.model.NotificationPluginInstanceView;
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
 * 验证通知发送的插件解析、默认源、错误映射、测试发送和事务边界。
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
    void usesExplicitPluginEnabledInstance() {
        FakePlugin plugin = new FakePlugin("system_notify_email");
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));

        NotificationSendResult result = service(plugin).send(new NotificationRequest(
                "system_notify_email",
                new NotificationMessage("user@example.com", "Title", "Body")));

        assertThat(result.notificationPluginId()).isEqualTo("system_notify_email");
        assertThat(result.notificationPluginInstanceId()).isEqualTo("email-primary");
        assertThat(plugin.lastInstance.getNotificationPluginInstanceId()).isEqualTo("email-primary");
        assertThat(plugin.lastMessage.content()).isEqualTo("Body");
    }

    @Test
    void usesDefaultPluginWhenPluginIdMissing() {
        FakePlugin plugin = new FakePlugin("system_notify_sms");
        instanceRepository.insert(instance("sms-mock", "system_notify_sms", true));
        settingRepository.saveDefaultNotificationPluginId("system_notify_sms");

        NotificationSendResult result = service(plugin).send(new NotificationRequest(
                null,
                new NotificationMessage("13800000000", null, "Body")));

        assertThat(result.notificationPluginInstanceId()).isEqualTo("sms-mock");
    }

    @Test
    void rejectsWhenDefaultPluginIsNotConfigured() {
        BusinessException error = catchThrowableOfType(
                () -> service(new FakePlugin("system_notify_email")).send(new NotificationRequest(
                        null,
                        new NotificationMessage("user@example.com", "Title", "Body"))),
                BusinessException.class);

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_DEFAULT_NOT_CONFIGURED);
    }

    @Test
    void rejectsUnknownPlugin() {
        BusinessException error = catchThrowableOfType(
                () -> service(new FakePlugin("system_notify_email")).send(new NotificationRequest(
                        "system_notify_missing",
                        new NotificationMessage("user@example.com", "Title", "Body"))),
                BusinessException.class);

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_PLUGIN_NOT_FOUND);
    }

    @Test
    void rejectsWhenPluginHasNoEnabledInstance() {
        BusinessException error = catchThrowableOfType(
                () -> service(new FakePlugin("system_notify_email")).send(new NotificationRequest(
                        "system_notify_email",
                        new NotificationMessage("user@example.com", "Title", "Body"))),
                BusinessException.class);

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_SOURCE_NOT_ENABLED);
    }

    @Test
    void rejectsBlankRecipientBeforePluginCall() {
        FakePlugin plugin = new FakePlugin("system_notify_email");
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));

        BusinessException error = catchThrowableOfType(
                () -> service(plugin).send(new NotificationRequest(
                        "system_notify_email",
                        new NotificationMessage(" ", "Title", "Body"))),
                BusinessException.class);

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.MISSING_PARAMS);
        assertThat(plugin.lastMessage).isNull();
    }

    @Test
    void mapsInvalidRecipientContractError() {
        FakePlugin plugin = new FakePlugin("system_notify_email");
        plugin.onSend = () -> {
            throw new NotificationPluginException(NotificationErrorCode.INVALID_RECIPIENT);
        };
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));

        BusinessException error = catchThrowableOfType(
                () -> service(plugin).send(new NotificationRequest(
                        "system_notify_email",
                        new NotificationMessage("invalid", "Title", "Body"))),
                BusinessException.class);

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.INVALID_NOTIFICATION_RECIPIENT);
    }

    @Test
    void mapsSendFailureContractError() {
        FakePlugin plugin = new FakePlugin("system_notify_email");
        plugin.onSend = () -> {
            throw new NotificationPluginException(NotificationErrorCode.SEND_FAILED);
        };
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));

        BusinessException error = catchThrowableOfType(
                () -> service(plugin).send(new NotificationRequest(
                        "system_notify_email",
                        new NotificationMessage("user@example.com", "Title", "Body"))),
                BusinessException.class);

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_SEND_FAILED);
    }

    @Test
    void mapsUnexpectedExceptionToSendFailure() {
        FakePlugin plugin = new FakePlugin("system_notify_email");
        plugin.onSend = () -> {
            throw new IllegalStateException("provider detail");
        };
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));

        BusinessException error = catchThrowableOfType(
                () -> service(plugin).send(new NotificationRequest(
                        "system_notify_email",
                        new NotificationMessage("user@example.com", "Title", "Body"))),
                BusinessException.class);

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_SEND_FAILED);
        assertThat(error.getMessage()).doesNotContain("provider detail");
    }

    @Test
    void sendToInstanceAllowsDisabledInstanceAndKeepsState() {
        FakePlugin plugin = new FakePlugin("system_notify_email");
        instanceRepository.insert(instance("email-backup", "system_notify_email", false));

        NotificationSendResult result = service(plugin).sendToInstance(
                "email-backup",
                new NotificationMessage("user@example.com", "Title", "Body"));

        assertThat(result.notificationPluginInstanceId()).isEqualTo("email-backup");
        assertThat(instanceRepository.findByInstanceIdIncludingDisabled("email-backup"))
                .get()
                .extracting(NotificationPluginInstance::isEnabled)
                .isEqualTo(false);
    }

    @Test
    void sendToInstanceRejectsMissingInstance() {
        BusinessException error = catchThrowableOfType(
                () -> service(new FakePlugin("system_notify_email")).sendToInstance(
                        "missing",
                        new NotificationMessage("user@example.com", "Title", "Body")),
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
    void suspendsCallerTransactionDuringSend() {
        FakePlugin plugin = new FakePlugin("system_notify_email");
        plugin.onSend = () -> assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
        instanceRepository.insert(instance("email-primary", "system_notify_email", true));
        NotificationService service = service(plugin);

        TransactionTemplate outer = new TransactionTemplate(transactionManager);
        outer.executeWithoutResult(status -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            service.send(new NotificationRequest(
                    "system_notify_email",
                    new NotificationMessage("user@example.com", "Title", "Body")));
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

    /** 可变行为的通知插件测试替身。 */
    private static final class FakePlugin implements NotificationPlugin {

        private final String pluginId;

        private Runnable onSend = () -> {
        };

        private NotificationPluginInstanceView lastInstance;

        private NotificationMessage lastMessage;

        private FakePlugin(String pluginId) {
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
        public void send(NotificationPluginInstanceView instance, NotificationMessage message) {
            this.lastInstance = instance;
            this.lastMessage = message;
            onSend.run();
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

        private String defaultPluginId;

        @Override
        public Optional<String> findDefaultNotificationPluginId() {
            return Optional.ofNullable(defaultPluginId);
        }

        @Override
        public void saveDefaultNotificationPluginId(String notificationPluginId) {
            this.defaultPluginId = notificationPluginId;
        }

        @Override
        public void clearDefaultNotificationPluginId() {
            this.defaultPluginId = null;
        }
    }
}
