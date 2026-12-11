package com.cu.identityhub.host.notification.service;

/**
 * 通知发送结果：记录本次实际使用的插件与实例，便于调用方和测试断言。
 *
 * @param notificationPluginId         实际使用的插件标识
 * @param notificationPluginInstanceId 实际使用的实例业务标识
 * @author kewen
 * @since 2026-12-07
 */
public record NotificationSendResult(String notificationPluginId, String notificationPluginInstanceId) {
}
