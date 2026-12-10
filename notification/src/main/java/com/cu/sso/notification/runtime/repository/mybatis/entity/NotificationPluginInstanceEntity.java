package com.cu.sso.notification.runtime.repository.mybatis.entity;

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

    /** 雪花主键。 */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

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

    /** 创建时间，毫秒。 */
    private long createTime;

    /** 更新时间，毫秒。 */
    private long updateTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    public long getCreateTime() {
        return createTime;
    }

    public void setCreateTime(long createTime) {
        this.createTime = createTime;
    }

    public long getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(long updateTime) {
        this.updateTime = updateTime;
    }
}
