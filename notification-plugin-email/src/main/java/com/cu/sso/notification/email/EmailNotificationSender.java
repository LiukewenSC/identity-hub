package com.cu.sso.notification.email;

import com.cu.sso.notification.core.model.NotificationMessage;

/**
 * 邮件通知发送接口：具体实现不得把 SMTP 凭据或邮件正文写进日志。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface EmailNotificationSender {

    /**
     * 按当前实例配置发送一封纯文本邮件。
     *
     * @param config  邮件实例配置
     * @param message 待发送消息
     */
    void send(EmailNotificationConfig config, NotificationMessage message);
}
