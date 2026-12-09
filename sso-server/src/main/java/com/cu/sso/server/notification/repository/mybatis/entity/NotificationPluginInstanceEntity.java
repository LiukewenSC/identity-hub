package com.cu.sso.server.notification.repository.mybatis.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * notification_plugin_instance 表的 MyBatis-Plus 实体。
 *
 * <p>只用于持久化映射，业务层继续使用 NotificationPluginInstance 领域模型。</p>
 *
 * @author kewen
 * @since 2026-12-09
 */
@TableName("notification_plugin_instance")
public class NotificationPluginInstanceEntity {

    /** 通知源 UUID，主键由服务层生成。 */
    @TableId(value = "notification_plugin_instance_uuid", type = IdType.INPUT)
    private String notificationPluginInstanceUuid;

    /** 通知源业务标识。 */
    private String notificationPluginInstanceId;

    /** 关联的通知插件 ID。 */
    private String notificationPluginId;

    /** 展示名称。 */
    private String name;

    /** 是否启用。 */
    private boolean enabled;

    /** 插件私有配置 JSON。 */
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
