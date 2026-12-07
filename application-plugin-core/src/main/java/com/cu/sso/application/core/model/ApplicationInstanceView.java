package com.cu.sso.application.core.model;

/**
 * 应用实例的插件侧只读视图：宿主把应用注册行映射为该视图后交给插件，
 * 使插件无需依赖宿主的持久化模型。
 *
 * <p>attributes 是插件私有配置 JSON，宿主 MUST NOT 以协议私有语义解释它。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class ApplicationInstanceView {

    /** 应用标识（宿主业务主键）。 */
    private final String applicationId;

    /** 应用展示名称。 */
    private final String applicationName;

    /** 应用绑定的插件标识。 */
    private final String applicationPluginId;

    /** 应用键：OAuth2/OIDC 为 client_id，SAML 为 entityID。 */
    private final String applicationKey;

    /** 插件私有配置 JSON，由插件自行解释。 */
    private final String attributes;

    public ApplicationInstanceView(String applicationId,
                                   String applicationName,
                                   String applicationPluginId,
                                   String applicationKey,
                                   String attributes) {
        this.applicationId = applicationId;
        this.applicationName = applicationName;
        this.applicationPluginId = applicationPluginId;
        this.applicationKey = applicationKey;
        this.attributes = attributes;
    }

    /** 返回应用标识。 */
    public String getApplicationId() {
        return applicationId;
    }

    /** 返回应用展示名称。 */
    public String getApplicationName() {
        return applicationName;
    }

    /** 返回应用绑定的插件标识。 */
    public String getApplicationPluginId() {
        return applicationPluginId;
    }

    /** 返回应用键（OAuth2/OIDC 为 client_id，SAML 为 entityID）。 */
    public String getApplicationKey() {
        return applicationKey;
    }

    /** 返回插件私有配置 JSON 原文。 */
    public String getAttributes() {
        return attributes;
    }
}
