package com.cu.sso.server.admin.application.dto;

import java.util.Map;

/**
 * 修改应用实例请求：实例标识/插件标识/实例键不可变，仅允许名称与插件配置。
 * @author kewen
 * @since 2026-12-07
 */
public record UpdateApplicationPluginInstanceRequest(
        String applicationPluginInstanceId,
        String applicationPluginId,
        String applicationPluginInstanceKey,
        String name,
        Map<String, Object> configValues) {
}
