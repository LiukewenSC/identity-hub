package com.cu.identityhub.plugin.notification.sms;

import com.cu.identityhub.plugin.notification.core.host.NotificationPluginBootstrap;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

import java.util.List;

/**
 * 短信通知插件的自动装配：宿主只需添加本模块依赖即可获得短信渠道。
 *
 * @author kewen
 * @since 2026-12-07
 */
@AutoConfiguration
public class SmsNotificationPluginAutoConfiguration {

    /**
     * 手机号规范化器。
     *
     * @return 手机号规范化器
     */
    @Bean
    public PhoneNumberNormalizer notificationSmsPhoneNumberNormalizer() {
        return new PhoneNumberNormalizer();
    }

    /**
     * v1 唯一的 mock provider 发送策略。
     *
     * @return mock 发送策略
     */
    @Bean
    public SmsProviderSender mockSmsProviderSender() {
        return new MockSmsProviderSender();
    }

    /**
     * 创建短信通知插件并执行宿主初始化回调。
     *
     * @param senders   已装配的 provider 发送策略
     * @param normalizer 手机号规范化器
     * @param bootstrap 宿主引导上下文
     * @return 短信通知插件
     */
    @Bean
    public SmsNotificationPlugin smsNotificationPlugin(List<SmsProviderSender> senders,
                                                       PhoneNumberNormalizer normalizer,
                                                       NotificationPluginBootstrap bootstrap) {
        SmsNotificationPlugin plugin = new SmsNotificationPlugin(senders, normalizer);
        plugin.initialize(bootstrap);
        return plugin;
    }
}
