package com.cu.sso.server.repository;

import java.util.Optional;

/**
 * 通知全局设置仓储：当前只保存默认通知插件标识。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface NotificationSettingRepository {

    /** 默认通知插件设置的键。 */
    String DEFAULT_NOTIFICATION_PLUGIN_ID = "default_notification_plugin_id";

    /**
     * 读取全局默认通知插件标识。
     *
     * @return 默认插件标识；未设置时为空
     */
    Optional<String> findDefaultNotificationPluginId();

    /**
     * 保存全局默认通知插件标识。
     *
     * @param notificationPluginId 插件标识
     */
    void saveDefaultNotificationPluginId(String notificationPluginId);

    /** 清空全局默认通知插件设置。 */
    void clearDefaultNotificationPluginId();
}
