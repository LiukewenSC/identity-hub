package com.cu.identityhub.plugin.notification.serverchan;

import com.cu.identityhub.plugin.notification.core.model.SystemNotificationMessage;

/**
 * ServerChan 发送策略：隔离插件编排与具体 HTTP 传输，便于替换和测试。
 *
 * @author kewen
 * @since 2026-12-09
 */
public interface ServerChanSender {

    /**
     * 使用实例配置把系统通知发送到 ServerChan。
     *
     * @param config  已校验的实例配置
     * @param message 系统通知消息
     */
    void send(ServerChanConfig config, SystemNotificationMessage message);
}
