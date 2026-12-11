package com.cu.identityhub.host.notification.internal.service;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.host.notification.NotificationSettingService;
import com.cu.identityhub.host.notification.NotificationSettings;
import com.cu.identityhub.host.notification.error.NotificationSourceErrors;
import com.cu.identityhub.host.notification.internal.repository.NotificationPluginInstanceRepository;
import com.cu.identityhub.host.notification.internal.repository.NotificationSettingRepository;
import com.cu.identityhub.plugin.notification.core.NotificationPlugin;
import com.cu.identityhub.plugin.notification.core.NotificationPluginRegistry;
import com.cu.identityhub.plugin.notification.core.SystemNotificationPlugin;
import com.cu.identityhub.plugin.notification.core.UserNotificationPlugin;
import org.springframework.transaction.annotation.Transactional;

/**
 * 通知全局设置服务实现：默认插件的类别与启用实例校验、系统收件人规则均在此承载。
 *
 * @author kewen
 * @since 2026-12-11
 */
public class DefaultNotificationSettingService implements NotificationSettingService {

    /** 通知全局设置仓储。 */
    private final NotificationSettingRepository settingRepository;

    /** 通知源实例仓储。 */
    private final NotificationPluginInstanceRepository instanceRepository;

    /** 通知插件注册表。 */
    private final NotificationPluginRegistry pluginRegistry;

    /**
     * 构造设置服务。
     *
     * @param settingRepository  通知全局设置仓储
     * @param instanceRepository 通知源实例仓储
     * @param pluginRegistry     通知插件注册表
     */
    public DefaultNotificationSettingService(NotificationSettingRepository settingRepository,
                                             NotificationPluginInstanceRepository instanceRepository,
                                             NotificationPluginRegistry pluginRegistry) {
        this.settingRepository = settingRepository;
        this.instanceRepository = instanceRepository;
        this.pluginRegistry = pluginRegistry;
    }

    @Override
    public NotificationSettings getSettings() {
        return new NotificationSettings(
                settingRepository.findDefaultUserNotificationPluginId().orElse(null),
                settingRepository.findDefaultSystemNotificationPluginId().orElse(null),
                settingRepository.findDefaultSystemNotificationRecipient().orElse(null));
    }

    @Override
    @Transactional
    public NotificationSettings setDefaultUserPlugin(String notificationPluginId) {
        if (notificationPluginId == null || notificationPluginId.isBlank()) {
            settingRepository.clearDefaultUserNotificationPluginId();
            return getSettings();
        }
        NotificationPlugin plugin = requireLoadedPlugin(notificationPluginId);
        if (!(plugin instanceof UserNotificationPlugin)) {
            throw new BusinessException(NotificationSourceErrors.NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED);
        }
        requireEnabledInstance(notificationPluginId);
        settingRepository.saveDefaultUserNotificationPluginId(notificationPluginId);
        return getSettings();
    }

    @Override
    @Transactional
    public NotificationSettings setDefaultSystemPlugin(String notificationPluginId, String recipient) {
        if (notificationPluginId == null || notificationPluginId.isBlank()) {
            settingRepository.clearSystemNotificationDefault();
            return getSettings();
        }
        NotificationPlugin plugin = requireLoadedPlugin(notificationPluginId);
        if (!(plugin instanceof SystemNotificationPlugin systemPlugin)) {
            throw new BusinessException(NotificationSourceErrors.NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED);
        }
        requireEnabledInstance(notificationPluginId);
        if (systemPlugin.requiresSystemRecipient()) {
            if (recipient == null || recipient.isBlank()) {
                throw new BusinessException(CommonErrors.MISSING_PARAMS, "recipient: REQUIRED");
            }
            settingRepository.saveDefaultSystemNotificationRecipient(recipient.trim());
        } else {
            // 不需要收件人的渠道不应保留旧渠道的收件人，避免后续切换时误用。
            settingRepository.clearDefaultSystemNotificationRecipient();
        }
        settingRepository.saveDefaultSystemNotificationPluginId(notificationPluginId);
        return getSettings();
    }

    /** 插件必须当前已加载。 */
    private NotificationPlugin requireLoadedPlugin(String pluginId) {
        return pluginRegistry.findByNotificationPluginId(pluginId)
                .orElseThrow(() -> new BusinessException(NotificationSourceErrors.NOTIFICATION_PLUGIN_NOT_FOUND));
    }

    /** 默认插件至少需要一个启用实例。 */
    private void requireEnabledInstance(String pluginId) {
        if (instanceRepository.findEnabledByPluginId(pluginId).isEmpty()) {
            throw new BusinessException(NotificationSourceErrors.NOTIFICATION_SOURCE_NOT_ENABLED);
        }
    }
}
