package com.cu.identityhub.plugin.authentication.smscode;

/**
 * 短信通知渠道发送端口：由独立桥接模块实现，认证插件不依赖通知插件契约。
 *
 * <p>该端口只接收已经渲染好的验证码短信内容；provider 配置、通知启用实例解析
 * 和发送失败映射由桥接模块与宿主负责。</p>
 *
 * @author kewen
 * @since 2026-12-09
 */
public interface SmsCodeNotificationSender {

    /**
     * 通过通知渠道发送验证码短信。
     *
     * @param message 手机号、验证码、有效期、轨迹标识与正文
     */
    void send(SmsCodeMessage message);
}
