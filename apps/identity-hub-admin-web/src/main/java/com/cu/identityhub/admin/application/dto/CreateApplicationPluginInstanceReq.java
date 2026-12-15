package com.cu.identityhub.admin.application.dto;

import com.cu.identityhub.core.json.JsonLongString;

import java.util.Map;

/**
 * 创建应用实例请求：宿主字段 + 插件 schema 驱动的配置值。
 * @author kewen
 * @since 2026-12-07
 */
public record CreateApplicationPluginInstanceReq(
        String applicationPluginInstanceId,
        String applicationPluginId,
        String applicationPluginInstanceKey,
        String name,
        Boolean enabled,
        Boolean requireSecondAuth,
        @JsonLongString Long systemId,
        @JsonLongString Long iconFileId,
        Map<String, Object> configValues) {
}
