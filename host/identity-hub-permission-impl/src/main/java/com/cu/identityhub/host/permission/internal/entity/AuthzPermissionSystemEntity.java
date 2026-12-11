package com.cu.identityhub.host.permission.internal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * authz_permission_system 表的 MyBatis-Plus 实体，只在 permission-system 内部使用。
 *
 * @author kewen
 * @since 2026-12-10
 */
@TableName("authz_permission_system")
public class AuthzPermissionSystemEntity {

    /** 雪花主键。 */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /** 全局唯一、不可变的权限系统 code。 */
    private String code;

    /** 展示名称。 */
    private String name;

    /** 描述。 */
    private String description;

    /** 是否为内置权限系统。 */
    private boolean builtin;

    /** 是否启用。 */
    private boolean enabled;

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

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public boolean isBuiltin() {
        return builtin;
    }

    public void setBuiltin(boolean builtin) {
        this.builtin = builtin;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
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
