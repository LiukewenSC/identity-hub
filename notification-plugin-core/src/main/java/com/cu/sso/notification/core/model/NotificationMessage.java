package com.cu.sso.notification.core.model;

/**
 * 通知消息：由调用方提供收件人、标题和正文，插件只做渠道适配。
 * v1 不渲染模板、不从用户目录解析收件人。
 *
 * @param recipient 收件人；邮件为邮箱、短信为手机号，未来渠道由插件解释
 * @param title     标题；短信等无标题渠道可忽略
 * @param content   正文
 * @author kewen
 * @since 2026-12-07
 */
public record NotificationMessage(String recipient, String title, String content) {
}
