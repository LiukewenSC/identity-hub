package com.cu.identityhub.plugin.authentication.core.model;

/**
 * 认证插件实例的不可变只读视图：插件仅通过此视图读取自身配置，
 * 不持有可写权限，也无法修改宿主的实例配置行。
 * 视图不含 user_field_mapping、enabled、displayOrder 等宿主专有字段。
 *
 * @param authenticationPluginInstanceId 认证插件实例的业务标识
 * @param authenticationPluginId         该实例绑定的插件 ID
 * @param name                           认证实例展示名称
 * @param attributes                     插件私有配置 JSON，可空按无配置处理
 * @author kewen
 * @since 2026-12-06
 */
public record AuthenticationPluginInstanceView(
        String authenticationPluginInstanceId,
        String authenticationPluginId,
        String name,
        String attributes) {
}
