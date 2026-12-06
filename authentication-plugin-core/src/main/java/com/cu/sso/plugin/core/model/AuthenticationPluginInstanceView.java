package com.cu.sso.plugin.core.model;

/**
 * 认证插件实例的插件侧只读视图：宿主把自己的实例实体映射为该视图后交给插件，
 * 使插件无需依赖宿主的持久化模型。
 * 视图刻意不包含 user_field_mapping、enabled、displayOrder 等宿主专用字段。
 *
 * @author kewen
 * @since 2026-12-06
 */
public final class AuthenticationPluginInstanceView {

    /** 认证插件实例对外业务标识。 */
    private final String authenticationPluginInstanceId;

    /** 该实例绑定的插件 ID。 */
    private final String authenticationPluginId;

    /** 认证插件实例展示名称。 */
    private final String name;

    /** 插件私有配置 JSON，由插件自行解释。 */
    private final String attributes;

    public AuthenticationPluginInstanceView(String authenticationPluginInstanceId,
                                            String authenticationPluginId,
                                            String name,
                                            String attributes) {
        this.authenticationPluginInstanceId = authenticationPluginInstanceId;
        this.authenticationPluginId = authenticationPluginId;
        this.name = name;
        this.attributes = attributes;
    }

    public String getAuthenticationPluginInstanceId() {
        return authenticationPluginInstanceId;
    }

    public String getAuthenticationPluginId() {
        return authenticationPluginId;
    }

    public String getName() {
        return name;
    }

    public String getAttributes() {
        return attributes;
    }
}
