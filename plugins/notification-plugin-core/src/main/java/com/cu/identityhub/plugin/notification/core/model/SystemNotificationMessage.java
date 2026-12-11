package com.cu.identityhub.plugin.notification.core.model;

/**
 * 系统通知消息：收件人由管理员的系统通知默认设置提供，业务调用方不传入。
 * 固定目的地渠道可以忽略 recipient，直接使用实例配置中的目的地。
 *
 * @param recipient 管理员配置的系统通知收件人；固定目的地渠道可忽略
 * @param title     标题；系统通知渠道通常要求非空
 * @param content   正文
 * @author kewen
 * @since 2026-12-08
 */
public record SystemNotificationMessage(String recipient, String title, String content) {
}
