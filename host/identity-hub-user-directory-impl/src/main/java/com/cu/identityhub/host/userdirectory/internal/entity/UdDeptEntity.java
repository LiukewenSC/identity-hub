package com.cu.identityhub.host.userdirectory.internal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * ud_dept 表的 MyBatis-Plus 实体，只在 user-directory 内部使用。
 *
 * @author kewen
 * @since 2026-12-09
 */
@TableName("ud_dept")
public class UdDeptEntity {

    /** 内部数字主键，由雪花算法生成；根部门固定为 0。 */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /** 稳定部门编码。 */
    private String deptCode;

    /** 部门名称。 */
    private String name;

    /** 父部门 ID；根部门为 NULL，顶级部门为 0。 */
    private Long parentId;

    /** 展示排序。 */
    private int sortOrder;

    /** 是否归档。 */
    private boolean archived;

    /** 创建时间，毫秒级时间戳。 */
    private long createTime;

    /** 更新时间，毫秒级时间戳。 */
    private long updateTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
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
