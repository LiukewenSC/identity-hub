package com.cu.sso.server.admin.notification.dto;

/**
 * 启用或禁用通知源请求。
 *
 * @param enabled 是否启用
 * @author kewen
 * @since 2026-12-07
 */
public record EnableNotificationSourceRequest(Boolean enabled) {
}
