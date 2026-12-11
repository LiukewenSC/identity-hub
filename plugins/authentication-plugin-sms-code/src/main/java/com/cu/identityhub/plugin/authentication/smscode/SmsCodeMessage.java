package com.cu.identityhub.plugin.authentication.smscode;

/**
 * 待发送的验证码短信内容。mock 通道会把手机号、验证码、有效期与轨迹标识
 * 写入本地一次性文件；真实通道只使用 body 作为短信正文。
 *
 * @author kewen
 * @since 2026-12-07
 */
public record SmsCodeMessage(String phone, String code, long expiresAt, String traceId, String body) {
}
