package com.cu.identityhub.plugin.notification.email;

import com.cu.identityhub.plugin.notification.core.model.UserNotificationMessage;

/**
 * 邮件通知发送接口：具体实现不得把 SMTP 凭据或邮件正文写进日志。
 *
 * <p>邮件最终总是发往一个明确地址，因此发送器统一接收用户通知消息，
 * 无论该地址来自业务调用方还是系统通知默认设置。</p>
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
    void send(EmailNotificationConfig config, UserNotificationMessage message);
}
