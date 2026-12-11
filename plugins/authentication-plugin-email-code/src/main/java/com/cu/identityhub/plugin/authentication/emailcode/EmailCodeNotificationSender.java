package com.cu.identityhub.plugin.authentication.emailcode;

/**
 * 邮件通知渠道发送端口：由独立桥接模块实现，认证插件不依赖通知插件契约。
 *
 * <p>该端口只接收已经渲染好的验证码邮件内容；SMTP 配置、通知启用实例解析
 * 和发送失败映射由桥接模块与宿主负责。</p>
 *
 * @author kewen
 * @since 2026-12-09
 */
public interface EmailCodeNotificationSender {

    /**
     * 通过通知渠道发送验证码邮件。
     *
     * @param message 收件人、主题与正文
     */
    void send(EmailCodeMessage message);
}
