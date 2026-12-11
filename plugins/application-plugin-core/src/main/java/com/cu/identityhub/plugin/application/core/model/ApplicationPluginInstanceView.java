package com.cu.identityhub.plugin.application.core.model;

/**
 * 应用插件实例的不可变只读视图：插件仅通过此视图读取自身配置，
 * 不持有可写权限，也无法修改宿主的应用实例配置行。
 *
 * <p>attributes 为插件私有配置 JSON，宿主 MUST NOT 向此视图注入协议私有配置；
 * applicationPluginInstanceKey 为协议实例键，插件自行决定如何将其映射为 client_id、entityID 等协议标识。</p>
 *
 * @param applicationPluginInstanceId 应用插件实例业务标识（宿主内部关联）
 * @param applicationPluginInstanceKey 协议实例键：OAuth2/OIDC 为 client_id，SAML 为 entityID
 * @param applicationPluginId          应用绑定的插件标识
 * @param name                         应用实例展示名称
 * @param attributes                   插件私有配置 JSON 原文
 * @author kewen
 * @since 2026-12-07
 */
public record ApplicationPluginInstanceView(
        String applicationPluginInstanceId,
        String applicationPluginInstanceKey,
        String applicationPluginId,
        String name,
        String attributes) {
}
