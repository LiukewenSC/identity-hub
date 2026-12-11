package com.cu.identityhub.host.notification.service;

import com.cu.identityhub.plugin.notification.core.model.SystemNotificationMessage;
import com.cu.identityhub.plugin.notification.core.model.UserNotificationMessage;

/**
 * 通知发送编排：按用户/系统类别解析插件与启用实例、做宿主通用校验并调用插件。
 * 发送在无事务上下文中执行，渠道语义由插件解释。
 *
 * @author kewen
 * @since 2026-12-11
 */
public interface NotificationService {

    /**
     * 发送用户通知：插件标识为空时使用用户通知默认插件。
     *
     * @param request 用户通知请求
     * @return 实际使用的插件与实例
     */
    NotificationSendResult sendUser(UserNotificationCommand request);

    /**
     * 发送系统通知：插件标识为空时使用系统通知默认插件，收件人来自系统通知默认设置。
     *
     * @param request 系统通知请求
     * @return 实际使用的插件与实例
     */
    NotificationSendResult sendSystem(SystemNotificationCommand request);

    /**
     * 按实例发送用户通知，允许使用禁用实例；用于管理面测试发送。
     *
     * @param notificationPluginInstanceId 实例业务标识
     * @param message                      用户通知消息
     * @return 实际使用的插件与实例
     */
    NotificationSendResult sendUserToInstance(String notificationPluginInstanceId, UserNotificationMessage message);

    /**
     * 按实例发送系统通知，允许使用禁用实例；用于管理面测试发送。
     *
     * @param notificationPluginInstanceId 实例业务标识
     * @param message                      系统通知消息
     * @return 实际使用的插件与实例
     */
    NotificationSendResult sendSystemToInstance(String notificationPluginInstanceId, SystemNotificationMessage message);
}
