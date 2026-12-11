package com.cu.identityhub.host.notification;

import com.cu.identityhub.core.exception.BusinessException;

/**
 * 通知全局设置服务：默认用户/系统插件及系统收件人的读写与合法性校验。
 *
 * @author kewen
 * @since 2026-12-11
 */
public interface NotificationSettingService {

    /** 读取当前全局设置。 */
    NotificationSettings getSettings();

    /**
     * 设置或清空用户通知默认插件；设置时要求插件支持用户通知且有启用实例。
     *
     * @param notificationPluginId 插件标识，为空表示清空
     * @return 更新后的设置
     * @throws BusinessException 插件未加载、不支持用户通知或没有启用实例时抛出
     */
    NotificationSettings setDefaultUserPlugin(String notificationPluginId);

    /**
     * 设置或清空系统通知默认插件；插件要求收件人时必须提供收件人。
     *
     * @param notificationPluginId 插件标识，为空表示清空系统默认与收件人
     * @param recipient            系统收件人（插件需要时必填）
     * @return 更新后的设置
     * @throws BusinessException 插件未加载、不支持系统通知、缺少收件人或没有启用实例时抛出
     */
    NotificationSettings setDefaultSystemPlugin(String notificationPluginId, String recipient);
}
