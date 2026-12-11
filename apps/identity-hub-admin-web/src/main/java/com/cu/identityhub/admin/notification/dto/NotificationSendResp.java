package com.cu.identityhub.admin.notification.dto;

/**
 * 通知测试发送响应：记录本次实际使用的插件与实例。
 *
 * @param notificationPluginId         实际使用的插件标识
 * @param notificationPluginInstanceId 实际使用的实例业务标识
 * @author kewen
 * @since 2026-12-10
 */
public record NotificationSendResp(String notificationPluginId, String notificationPluginInstanceId) {
}
