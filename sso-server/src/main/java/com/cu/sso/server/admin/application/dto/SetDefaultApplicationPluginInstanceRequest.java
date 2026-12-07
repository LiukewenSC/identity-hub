package com.cu.sso.server.admin.application.dto;

/**
 * 设置或清除默认应用请求。
 */
public record SetDefaultApplicationPluginInstanceRequest(Boolean defaultApplication) {
}
