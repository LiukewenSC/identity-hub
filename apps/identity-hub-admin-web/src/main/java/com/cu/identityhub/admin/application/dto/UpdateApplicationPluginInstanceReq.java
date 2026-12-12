package com.cu.identityhub.admin.application.dto;

import com.cu.identityhub.core.json.JsonLongString;

import java.util.Map;

/**
 * 修改应用实例请求：实例标识/插件标识/实例键不可变，仅允许名称、绑定和插件配置。
 * @author kewen
 * @since 2026-12-07
 */
public record UpdateApplicationPluginInstanceReq(
        String applicationPluginInstanceId,
        String applicationPluginId,
        String applicationPluginInstanceKey,
        String name,
        @JsonLongString Long systemId,
        Map<String, Object> configValues,
        Boolean requireSecondAuth) {
}
