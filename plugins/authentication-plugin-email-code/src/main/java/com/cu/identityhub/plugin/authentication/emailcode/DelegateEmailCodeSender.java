package com.cu.identityhub.plugin.authentication.emailcode;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;

/**
 * 按实例的 {@code deliveryMode} 选择邮件发送通道：
 * {@code own} 使用认证源自己的 SMTP 发送器，{@code notification} 使用通知桥接端口。
 *
 * <p>桥接模块未装配时，notification 模式返回稳定的配置错误，不回退到 SMTP。</p>
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class DelegateEmailCodeSender implements EmailCodeSender {

    private final EmailCodeSender ownSender;

    private final EmailCodeNotificationSender notificationSender;

    /**
     * 构造模式路由发送器。
     *
     * @param ownSender          独立 SMTP 发送器
     * @param notificationSender 通知桥接发送器；未装配时为 null
     */
    public DelegateEmailCodeSender(EmailCodeSender ownSender,
                                   EmailCodeNotificationSender notificationSender) {
        this.ownSender = ownSender;
        this.notificationSender = notificationSender;
    }

    @Override
    public void send(EmailCodePluginConfig config, EmailCodeMessage message) {
        if (config.isNotificationMode()) {
            if (notificationSender == null) {
                throw AuthenticationException.config(
                        AuthenticationPluginErrors.NOTIFICATION_CHANNEL_NOT_CONFIGURED);
            }
            notificationSender.send(message);
            return;
        }
        ownSender.send(config, message);
    }
}
