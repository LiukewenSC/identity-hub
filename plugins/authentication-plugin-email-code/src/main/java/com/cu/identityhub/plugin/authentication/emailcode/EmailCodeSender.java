package com.cu.identityhub.plugin.authentication.emailcode;

/**
 * 验证码邮件发送接口：具体渠道实现不得把 SMTP 凭据或邮件正文写进日志。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface EmailCodeSender {

    /** 按当前实例配置发送一封验证码邮件。 */
    void send(EmailCodePluginConfig config, EmailCodeMessage message);
}
