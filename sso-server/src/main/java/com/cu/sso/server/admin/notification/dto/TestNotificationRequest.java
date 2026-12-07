package com.cu.sso.server.admin.notification.dto;

/**
 * 通知源测试发送请求。
 *
 * @param recipient 收件人；邮件为邮箱、短信为手机号
 * @param title     标题；短信可忽略
 * @param content   正文
 * @author kewen
 * @since 2026-12-07
 */
public record TestNotificationRequest(String recipient, String title, String content) {
}
