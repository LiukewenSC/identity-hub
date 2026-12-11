package com.cu.identityhub.plugin.notification.sms;

/**
 * 短信 provider 发送策略：mock、阿里、腾讯等实现各自负责网络细节，
 * 插件按实例配置的 provider 选择策略。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface SmsProviderSender {

    /**
     * provider 标识，必须与实例配置中的 provider 取值一致。
     *
     * @return provider 标识
     */
    String provider();

    /**
     * 发送一条短信通知。
     *
     * @param config  当前实例配置
     * @param phone   已规范化的手机号
     * @param content 短信正文
     */
    void send(SmsNotificationConfig config, String phone, String content);
}
