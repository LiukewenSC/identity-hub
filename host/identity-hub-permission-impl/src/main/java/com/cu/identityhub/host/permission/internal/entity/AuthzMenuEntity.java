package com.cu.identityhub.host.permission.internal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * authz_menu 表的 MyBatis-Plus 实体，只在 permission-system 内部使用。
 *
 * @author kewen
 * @since 2026-12-10
 */
@TableName("authz_menu")
public class AuthzMenuEntity {

    /** 雪花主键。 */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属权限系统。 */
    private Long systemId;

    /** 父菜单 ID，0 表示根。 */
    private Long parentId;

    /** 权限系统内唯一、不可变的菜单 code。 */
    private String code;

    /** 展示名称。 */
    private String name;

    /** 菜单类型：DIRECTORY / MENU / BUTTON / EXTERNAL。 */
    private String type;

    /** 前端路由路径。 */
    private String path;

    /** 重定向路径。 */
    private String redirect;

    /** 前端组件名。 */
    private String component;

    /** 图标。 */
    private String icon;

    /** 排序值。 */
    private int sortOrder;

    /** 是否隐藏于侧栏。 */
    private boolean hidden;

    /** 前端元信息 JSON。 */
    private String meta;

    /** 关联功能 ID。 */
    private Long functionId;

    /** 关联操作码；`*` 或空表示任意授权。 */
    private String operationCode;

    /** 描述。 */
    private String description;

    /** 是否软删除。 */
    private boolean deleted;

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

    public Long getSystemId() {
        return systemId;
    }

    public void setSystemId(Long systemId) {
        this.systemId = systemId;
    }

    public Long getParentId() {
        return parentId;
    }

    public void setParentId(Long parentId) {
        this.parentId = parentId;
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

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public String getRedirect() {
        return redirect;
    }

    public void setRedirect(String redirect) {
        this.redirect = redirect;
    }

    public String getComponent() {
        return component;
    }

    public void setComponent(String component) {
        this.component = component;
    }

    public String getIcon() {
        return icon;
    }

    public void setIcon(String icon) {
        this.icon = icon;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public boolean isHidden() {
        return hidden;
    }

    public void setHidden(boolean hidden) {
        this.hidden = hidden;
    }

    public String getMeta() {
        return meta;
    }

    public void setMeta(String meta) {
        this.meta = meta;
    }

    public Long getFunctionId() {
        return functionId;
    }

    public void setFunctionId(Long functionId) {
        this.functionId = functionId;
    }

    public String getOperationCode() {
        return operationCode;
    }

    public void setOperationCode(String operationCode) {
        this.operationCode = operationCode;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public boolean isDeleted() {
        return deleted;
    }

    public void setDeleted(boolean deleted) {
        this.deleted = deleted;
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
