package com.cu.identityhub.plugin.authentication.smscode;

/**
 * 验证码短信发送接口：具体渠道实现不得把通道密钥或验证码写进日志。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface SmsCodeSender {

    /** 按当前实例配置发送一条验证码短信。 */
    void send(SmsCodePluginConfig config, SmsCodeMessage message);
}
