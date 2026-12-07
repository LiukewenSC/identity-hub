package com.cu.sso.application.core.model;

/**
 * 应用插件实例的插件侧只读视图：宿主把 application_plugin_instance 行映射为
 * 该视图后交给插件，使插件无需依赖宿主的持久化模型。
 *
 * <p>attributes 是插件私有配置 JSON，宿主 MUST NOT 以协议私有语义解释它；
 * applicationPluginInstanceKey 是宿主保存的协议侧路由键，宿主只做等值查找，
 * 由插件把它映射为 client_id、entityID 或其他协议标识。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class ApplicationPluginInstanceView {

    /** 应用插件实例业务标识（宿主业务主键）。 */
    private final String applicationPluginInstanceId;

    /** 协议侧标识：OAuth2/OIDC 为 client_id，SAML 为 entityID。 */
    private final String applicationPluginInstanceKey;

    /** 应用绑定的插件标识。 */
    private final String applicationPluginId;

    /** 应用实例展示名称。 */
    private final String name;

    /** 插件私有配置 JSON，由插件自行解释。 */
    private final String attributes;

    public ApplicationPluginInstanceView(String applicationPluginInstanceId,
                                         String applicationPluginInstanceKey,
                                         String applicationPluginId,
                                         String name,
                                         String attributes) {
        this.applicationPluginInstanceId = applicationPluginInstanceId;
        this.applicationPluginInstanceKey = applicationPluginInstanceKey;
        this.applicationPluginId = applicationPluginId;
        this.name = name;
        this.attributes = attributes;
    }

    /** 返回应用插件实例业务标识。 */
    public String getApplicationPluginInstanceId() {
        return applicationPluginInstanceId;
    }

    /** 返回协议侧实例键。 */
    public String getApplicationPluginInstanceKey() {
        return applicationPluginInstanceKey;
    }

    /** 返回应用绑定的插件标识。 */
    public String getApplicationPluginId() {
        return applicationPluginId;
    }

    /** 返回应用实例展示名称。 */
    public String getName() {
        return name;
    }

    /** 返回插件私有配置 JSON 原文。 */
    public String getAttributes() {
        return attributes;
    }
}
