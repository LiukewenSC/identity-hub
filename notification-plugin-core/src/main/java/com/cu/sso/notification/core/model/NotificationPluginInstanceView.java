package com.cu.sso.notification.core.model;

/**
 * 通知插件实例的插件侧只读视图：宿主把自己的实例实体映射为该视图后交给插件，
 * 使插件无需依赖宿主的持久化模型。
 *
 * <p>视图刻意不包含 enabled、默认标记、审计字段等宿主专用信息。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class NotificationPluginInstanceView {

    /** 通知源实例对外业务标识。 */
    private final String notificationPluginInstanceId;

    /** 该实例绑定的通知插件 ID。 */
    private final String notificationPluginId;

    /** 通知源实例展示名称。 */
    private final String name;

    /** 插件私有配置 JSON，由插件自行解释。 */
    private final String attributes;

    /**
     * 构造插件侧实例视图。
     *
     * @param notificationPluginInstanceId 实例业务标识
     * @param notificationPluginId         插件标识
     * @param name                         实例展示名称
     * @param attributes                   插件私有配置 JSON
     */
    public NotificationPluginInstanceView(String notificationPluginInstanceId,
                                          String notificationPluginId,
                                          String name,
                                          String attributes) {
        this.notificationPluginInstanceId = notificationPluginInstanceId;
        this.notificationPluginId = notificationPluginId;
        this.name = name;
        this.attributes = attributes;
    }

    public String getNotificationPluginInstanceId() {
        return notificationPluginInstanceId;
    }

    public String getNotificationPluginId() {
        return notificationPluginId;
    }

    public String getName() {
        return name;
    }

    public String getAttributes() {
        return attributes;
    }
}
