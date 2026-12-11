package com.cu.identityhub.host.notification.service;

/**
 * 系统通知发送请求：插件标识可为空，为空时使用系统通知默认插件；
 * 系统收件人由宿主从系统通知默认设置解析，业务调用方不提供。
 *
 * @param notificationPluginId 通知插件标识；为空表示使用系统通知默认插件
 * @param title                标题
 * @param content              正文
 * @author kewen
 * @since 2026-12-08
 */
public record SystemNotificationCommand(String notificationPluginId, String title, String content) {
}
