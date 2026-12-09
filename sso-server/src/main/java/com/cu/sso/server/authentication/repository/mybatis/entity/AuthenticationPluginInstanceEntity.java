package com.cu.sso.server.authentication.repository.mybatis.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * authentication_plugin_instance 表的 MyBatis-Plus 实体。
 *
 * <p>只用于持久化映射，业务层继续使用 AuthenticationPluginInstance 领域模型。</p>
 *
 * @author kewen
 * @since 2026-12-09
 */
@TableName("authentication_plugin_instance")
public class AuthenticationPluginInstanceEntity {

    /** 认证源 UUID，主键由服务层生成。 */
    @TableId(value = "authentication_plugin_instance_uuid", type = IdType.INPUT)
    private String authenticationPluginInstanceUuid;

    /** 认证源业务标识。 */
    private String authenticationPluginInstanceId;

    /** 关联的认证插件 ID。 */
    private String authenticationPluginId;

    /** 展示名称。 */
    private String name;

    /** 安全等级。 */
    private int securityLevel;

    /** 是否启用。 */
    private boolean enabled;

    /** 展示排序。 */
    private int displayOrder;

    /** 插件私有配置 JSON。 */
    private String authPluginAttributes;

    /** 本地账号字段映射。 */
    private String userFieldMapping;

    public String getAuthenticationPluginInstanceUuid() {
        return authenticationPluginInstanceUuid;
    }

    public void setAuthenticationPluginInstanceUuid(String authenticationPluginInstanceUuid) {
        this.authenticationPluginInstanceUuid = authenticationPluginInstanceUuid;
    }

    public String getAuthenticationPluginInstanceId() {
        return authenticationPluginInstanceId;
    }

    public void setAuthenticationPluginInstanceId(String authenticationPluginInstanceId) {
        this.authenticationPluginInstanceId = authenticationPluginInstanceId;
    }

    public String getAuthenticationPluginId() {
        return authenticationPluginId;
    }

    public void setAuthenticationPluginId(String authenticationPluginId) {
        this.authenticationPluginId = authenticationPluginId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getSecurityLevel() {
        return securityLevel;
    }

    public void setSecurityLevel(int securityLevel) {
        this.securityLevel = securityLevel;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }

    public void setDisplayOrder(int displayOrder) {
        this.displayOrder = displayOrder;
    }

    public String getAuthPluginAttributes() {
        return authPluginAttributes;
    }

    public void setAuthPluginAttributes(String authPluginAttributes) {
        this.authPluginAttributes = authPluginAttributes;
    }

    public String getUserFieldMapping() {
        return userFieldMapping;
    }

    public void setUserFieldMapping(String userFieldMapping) {
        this.userFieldMapping = userFieldMapping;
    }
}
