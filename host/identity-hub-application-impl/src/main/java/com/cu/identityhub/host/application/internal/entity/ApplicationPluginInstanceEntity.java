package com.cu.identityhub.host.application.internal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * application_plugin_instance 表的 MyBatis-Plus 实体。
 *
 * <p>只用于持久化映射，业务层继续使用 ApplicationPluginInstanceBo 领域模型。</p>
 *
 * @author kewen
 * @since 2026-12-09
 */
@TableName("application_plugin_instance")
public class ApplicationPluginInstanceEntity {

    /** 雪花主键。 */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /** 应用实例业务标识。 */
    private String applicationPluginInstanceId;

    /** 关联的应用插件 ID。 */
    private String applicationPluginId;

    /** 协议侧实例键。 */
    private String applicationPluginInstanceKey;

    /** 展示名称。 */
    private String name;

    /** 是否启用。 */
    private boolean enabled;

    /**
     * 是否要求第二步认证；登录策略是宿主字段而非插件私有配置，
     * 因此单列存放，应用插件的 attributes 不得携带该语义。
     */
    private boolean requireSecondAuth;

    /** 插件私有配置 JSON。 */
    private String applicationPluginAttributes;

    /** 绑定的权限系统 ID；为空表示没有业务权限系统。 */
    private Long systemId;

    /** 应用图标文件 ID（宿主字段）；为空表示未配置图标。 */
    private Long iconFileId;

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

    public String getApplicationPluginInstanceId() {
        return applicationPluginInstanceId;
    }

    public void setApplicationPluginInstanceId(String applicationPluginInstanceId) {
        this.applicationPluginInstanceId = applicationPluginInstanceId;
    }

    public String getApplicationPluginId() {
        return applicationPluginId;
    }

    public void setApplicationPluginId(String applicationPluginId) {
        this.applicationPluginId = applicationPluginId;
    }

    public String getApplicationPluginInstanceKey() {
        return applicationPluginInstanceKey;
    }

    public void setApplicationPluginInstanceKey(String applicationPluginInstanceKey) {
        this.applicationPluginInstanceKey = applicationPluginInstanceKey;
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

    public boolean isRequireSecondAuth() {
        return requireSecondAuth;
    }

    public void setRequireSecondAuth(boolean requireSecondAuth) {
        this.requireSecondAuth = requireSecondAuth;
    }

    public String getApplicationPluginAttributes() {
        return applicationPluginAttributes;
    }

    public void setApplicationPluginAttributes(String applicationPluginAttributes) {
        this.applicationPluginAttributes = applicationPluginAttributes;
    }

    public Long getIconFileId() {
        return iconFileId;
    }

    public void setIconFileId(Long iconFileId) {
        this.iconFileId = iconFileId;
    }

    public Long getSystemId() {
        return systemId;
    }

    public void setSystemId(Long systemId) {
        this.systemId = systemId;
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
