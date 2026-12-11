package com.cu.identityhub.host.userdirectory.internal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * ud_user_dept 表的 MyBatis-Plus 实体，只在 user-directory 内部使用。
 *
 * @author kewen
 * @since 2026-12-09
 */
@TableName("ud_user_dept")
public class UdUserDeptEntity {

    /** 内部数字主键，由雪花算法生成。 */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /** 用户数字 ID。 */
    private Long userId;

    /** 部门数字 ID。 */
    private Long deptId;

    /** 是否主部门。 */
    @TableField("is_primary")
    private boolean primaryAssignment;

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

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public Long getDeptId() {
        return deptId;
    }

    public void setDeptId(Long deptId) {
        this.deptId = deptId;
    }

    public boolean isPrimaryAssignment() {
        return primaryAssignment;
    }

    public void setPrimaryAssignment(boolean primaryAssignment) {
        this.primaryAssignment = primaryAssignment;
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
