package com.cu.sso.server.admin.application.dto;

/**
 * 设置或清除默认应用请求。
 * @author kewen
 * @since 2026-12-07
 */
public record SetDefaultApplicationPluginInstanceRequest(Boolean defaultApplication) {
}
