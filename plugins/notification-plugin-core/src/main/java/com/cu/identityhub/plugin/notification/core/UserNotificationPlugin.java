package com.cu.identityhub.plugin.notification.core;

import com.cu.identityhub.plugin.notification.core.model.NotificationPluginInstanceView;
import com.cu.identityhub.plugin.notification.core.model.UserNotificationMessage;

/**
 * 用户通知插件能力：收件人由业务调用方提供，插件负责渠道格式校验与发送。
 *
 * <p>邮件、短信等面向具体用户的通知渠道实现该接口。插件只实现自己支持的能力，
 * 不支持用户通知的插件不得实现本接口。</p>
 *
 * @author kewen
 * @since 2026-12-08
 */
public interface UserNotificationPlugin extends NotificationPlugin {

    /**
     * 向调用方指定的收件人发送用户通知。
     *
     * @param instance 通知源实例只读视图
     * @param message  用户通知消息
     */
    void send(NotificationPluginInstanceView instance, UserNotificationMessage message);
}
