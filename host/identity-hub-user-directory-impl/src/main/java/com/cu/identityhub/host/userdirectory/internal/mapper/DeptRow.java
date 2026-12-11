package com.cu.identityhub.host.userdirectory.internal.mapper;

/**
 * 部门树/列表查询的原始行，包含关联用户数。
 *
 * @author kewen
 * @since 2026-12-09
 */
public class DeptRow {

    /** 部门数字 ID。 */
    private long id;

    /** 稳定部门编码。 */
    private String deptCode;

    /** 部门名称。 */
    private String name;

    /** 父部门数字 ID；根部门为 null。 */
    private Long parentId;

    /** 展示排序。 */
    private int sortOrder;

    /** 是否归档。 */
    private boolean archived;

    /** 关联用户数（含兼职和归档用户）。 */
    private int userCount;

    /** 直接归属该部门且未归档的主部门用户数。 */
    private int primaryUserCount;

    /** 创建时间，毫秒级时间戳。 */
    private long createdAt;

    /** 更新时间，毫秒级时间戳。 */
    private long updatedAt;

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getDeptCode() {
        return deptCode;
    }

    public void setDeptCode(String deptCode) {
        this.deptCode = deptCode;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Long getParentId() {
        return parentId;
    }

    public void setParentId(Long parentId) {
        this.parentId = parentId;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public boolean isArchived() {
        return archived;
    }

    public void setArchived(boolean archived) {
        this.archived = archived;
    }

    public int getUserCount() {
        return userCount;
    }

    public void setUserCount(int userCount) {
        this.userCount = userCount;
    }

    public int getPrimaryUserCount() {
        return primaryUserCount;
    }

    public void setPrimaryUserCount(int primaryUserCount) {
        this.primaryUserCount = primaryUserCount;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(long updatedAt) {
        this.updatedAt = updatedAt;
    }
}
