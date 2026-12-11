package com.cu.identityhub.plugin.notification.core.model;

/**
 * 用户通知消息：收件人由业务调用方提供，插件只做渠道适配。
 * v1 不渲染模板、不从用户目录解析收件人。
 *
 * @param recipient 收件人；邮件为邮箱、短信为手机号，渠道由插件解释
 * @param title     标题；短信等无标题渠道可忽略
 * @param content   正文
 * @author kewen
 * @since 2026-12-08
 */
public record UserNotificationMessage(String recipient, String title, String content) {
}
