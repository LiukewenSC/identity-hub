package com.cu.sso.server.notification.domain;

/**
 * 通知源实例配置：描述某个通知插件下的一份具体配置。
 *
 * <p>同一插件最多一个启用实例；实例创建后默认禁用，启用与禁用走独立端点。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public class NotificationPluginInstance {

    /** 通知源 UUID，由服务端生成。 */
    private String notificationPluginInstanceUuid;

    /** 通知源业务标识，管理接口按此查找。 */
    private String notificationPluginInstanceId;

    /** 关联的通知插件 ID，插件注册表按此查找。 */
    private String notificationPluginId;

    /** 通知源展示名称。 */
    private String name;

    /** 是否启用；同一插件最多一个启用实例。 */
    private boolean enabled;

    /** 插件私有配置 JSON，由具体通知插件解释。 */
    private String notificationPluginAttributes;

    public String getNotificationPluginInstanceUuid() {
        return notificationPluginInstanceUuid;
    }

    public void setNotificationPluginInstanceUuid(String notificationPluginInstanceUuid) {
        this.notificationPluginInstanceUuid = notificationPluginInstanceUuid;
    }

    public String getNotificationPluginInstanceId() {
        return notificationPluginInstanceId;
    }

    public void setNotificationPluginInstanceId(String notificationPluginInstanceId) {
        this.notificationPluginInstanceId = notificationPluginInstanceId;
    }

    public String getNotificationPluginId() {
        return notificationPluginId;
    }

    public void setNotificationPluginId(String notificationPluginId) {
        this.notificationPluginId = notificationPluginId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getNotificationPluginAttributes() {
        return notificationPluginAttributes;
    }

    public void setNotificationPluginAttributes(String notificationPluginAttributes) {
        this.notificationPluginAttributes = notificationPluginAttributes;
    }
}
