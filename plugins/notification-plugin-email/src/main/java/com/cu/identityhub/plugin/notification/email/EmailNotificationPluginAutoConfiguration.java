package com.cu.identityhub.plugin.notification.email;

import com.cu.identityhub.plugin.notification.core.host.NotificationPluginBootstrap;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * 邮件通知插件的自动装配：宿主只需添加本模块依赖即可获得邮件渠道。
 *
 * @author kewen
 * @since 2026-12-07
 */
@AutoConfiguration
public class EmailNotificationPluginAutoConfiguration {

    /**
     * SMTP 邮件发送器。
     *
     * @return 邮件发送器
     */
    @Bean
    public EmailNotificationSender emailNotificationSender() {
        return new SmtpEmailNotificationSender();
    }

    /**
     * 创建邮件通知插件并执行宿主初始化回调。
     *
     * @param sender    邮件发送器
     * @param bootstrap 宿主引导上下文
     * @return 邮件通知插件
     */
    @Bean
    public EmailNotificationPlugin emailNotificationPlugin(EmailNotificationSender sender,
                                                           NotificationPluginBootstrap bootstrap) {
        EmailNotificationPlugin plugin = new EmailNotificationPlugin(sender);
        plugin.initialize(bootstrap);
        return plugin;
    }
}
