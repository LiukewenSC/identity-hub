package com.cu.identityhub.plugin.notification.serverchan;

import com.cu.identityhub.plugin.notification.core.SystemNotificationPlugin;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginInstanceView;
import com.cu.identityhub.plugin.notification.core.model.SystemNotificationMessage;

/**
 * ServerChan 系统通知插件：解析实例 SendKey 配置，并把系统通知委托给发送器。
 *
 * <p>该插件只实现系统通知能力，目的地由实例配置的 SendKey 固定，
 * 因此不需要宿主提供系统通知收件人，消息中的 recipient 被忽略。</p>
 *
 * @author kewen
 * @since 2026-12-09
 */
public class ServerChanNotificationPlugin implements SystemNotificationPlugin {

    /** 插件标识，与 schema 资源目录、宿主插件目录保持一致。 */
    private static final String PLUGIN_ID = "system_notify_serverchan";

    /** 发送策略；插件只负责解析实例配置和编排。 */
    private final ServerChanSender sender;

    /**
     * 构造 ServerChan 通知插件。
     *
     * @param sender ServerChan 发送器
     */
    public ServerChanNotificationPlugin(ServerChanSender sender) {
        this.sender = sender;
    }

    @Override
    public String notificationPluginId() {
        return PLUGIN_ID;
    }

    @Override
    public String displayName() {
        return "ServerChan";
    }

    @Override
    public boolean requiresSystemRecipient() {
        return false;
    }

    /**
     * 解析实例 SendKey 并发送；固定目的地渠道忽略消息收件人。
     *
     * @param instance 通知源实例只读视图
     * @param message  系统通知消息
     */
    @Override
    public void send(NotificationPluginInstanceView instance, SystemNotificationMessage message) {
        ServerChanConfig config = ServerChanConfig.fromJson(instance.attributes());
        // 推送对象由实例 SendKey 决定，消息中的 recipient 不参与发送。
        sender.send(config, message);
    }
}
