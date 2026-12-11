package com.cu.identityhub.plugin.authentication.emailcode;

/**
 * 待发送的验证码邮件内容。
 *
 * @author kewen
 * @since 2026-12-07
 */
public record EmailCodeMessage(String to, String subject, String body) {
}
