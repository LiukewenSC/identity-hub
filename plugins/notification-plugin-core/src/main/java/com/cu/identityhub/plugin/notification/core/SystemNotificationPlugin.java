package com.cu.identityhub.plugin.notification.core;

import com.cu.identityhub.plugin.notification.core.model.NotificationPluginInstanceView;
import com.cu.identityhub.plugin.notification.core.model.SystemNotificationMessage;

/**
 * 系统通知插件能力：收件人由宿主的系统通知默认设置提供，固定目的地渠道可以声明不需要收件人。
 *
 * <p>ServerChan、Webhook 等面向运维或管理员的通知渠道实现该接口。插件只实现自己支持的能力，
 * 不支持系统通知的插件不得实现本接口。</p>
 *
 * @author kewen
 * @since 2026-12-08
 */
public interface SystemNotificationPlugin extends NotificationPlugin {

    /**
     * 系统通知是否需要管理员配置收件人。
     *
     * <p>邮件等需要明确收件人的渠道返回 true；ServerChan 等目的地由实例配置固定的渠道
     * 返回 false 并忽略消息中的收件人。</p>
     *
     * @return true 表示宿主必须提供系统通知收件人
     */
    default boolean requiresSystemRecipient() {
        return false;
    }

    /**
     * 发送系统通知。
     *
     * @param instance 通知源实例只读视图
     * @param message  系统通知消息
     */
    void send(NotificationPluginInstanceView instance, SystemNotificationMessage message);
}
