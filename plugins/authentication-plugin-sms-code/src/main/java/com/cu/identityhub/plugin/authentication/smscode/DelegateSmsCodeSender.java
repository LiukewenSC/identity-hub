package com.cu.identityhub.plugin.authentication.smscode;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;

/**
 * 按实例的 {@code deliveryMode} 选择短信发送通道：
 * {@code own} 使用认证源 mock 发送器，{@code notification} 使用通知桥接端口。
 *
 * <p>桥接模块未装配时，notification 模式返回稳定的配置错误，不回退到 mock 通道。</p>
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class DelegateSmsCodeSender implements SmsCodeSender {

    private final SmsCodeSender ownSender;

    private final SmsCodeNotificationSender notificationSender;

    /**
     * 构造模式路由发送器。
     *
     * @param ownSender          独立 mock 发送器
     * @param notificationSender 通知桥接发送器；未装配时为 null
     */
    public DelegateSmsCodeSender(SmsCodeSender ownSender,
                                 SmsCodeNotificationSender notificationSender) {
        this.ownSender = ownSender;
        this.notificationSender = notificationSender;
    }

    @Override
    public void send(SmsCodePluginConfig config, SmsCodeMessage message) {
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
