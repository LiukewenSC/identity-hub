package com.cu.identityhub.host.notification.internal.repository;

import java.util.Optional;

/**
 * 通知全局设置仓储：保存用户通知默认插件、系统通知默认插件和系统通知收件人。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface NotificationSettingRepository {

    /** 用户通知默认插件标识的设置键。 */
    String DEFAULT_USER_NOTIFICATION_PLUGIN_ID = "default_user_notification_plugin_id";

    /** 系统通知默认插件标识的设置键。 */
    String DEFAULT_SYSTEM_NOTIFICATION_PLUGIN_ID = "default_system_notification_plugin_id";

    /** 系统通知收件人的设置键。 */
    String DEFAULT_SYSTEM_NOTIFICATION_RECIPIENT = "default_system_notification_recipient";

    /**
     * 读取用户通知默认插件标识。
     *
     * @return 默认插件标识；未设置时为空
     */
    Optional<String> findDefaultUserNotificationPluginId();

    /**
     * 保存用户通知默认插件标识。
     *
     * @param notificationPluginId 插件标识
     */
    void saveDefaultUserNotificationPluginId(String notificationPluginId);

    /** 清空用户通知默认插件设置。 */
    void clearDefaultUserNotificationPluginId();

    /**
     * 读取系统通知默认插件标识。
     *
     * @return 默认插件标识；未设置时为空
     */
    Optional<String> findDefaultSystemNotificationPluginId();

    /**
     * 保存系统通知默认插件标识。
     *
     * @param notificationPluginId 插件标识
     */
    void saveDefaultSystemNotificationPluginId(String notificationPluginId);

    /**
     * 读取系统通知收件人。
     *
     * @return 收件人；未设置时为空
     */
    Optional<String> findDefaultSystemNotificationRecipient();

    /**
     * 保存系统通知收件人。
     *
     * @param recipient 收件人
     */
    void saveDefaultSystemNotificationRecipient(String recipient);

    /** 清空系统通知收件人，保留系统通知默认插件设置。 */
    void clearDefaultSystemNotificationRecipient();

    /** 清空系统通知默认插件和系统通知收件人。 */
    void clearSystemNotificationDefault();
}
