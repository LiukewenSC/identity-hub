package com.cu.identityhub.host.userdirectory.internal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * ud_user_credential 表的 MyBatis-Plus 实体，只在 user-directory 内部使用。
 *
 * @author kewen
 * @since 2026-12-09
 */
@TableName("ud_user_credential")
public class UdUserCredentialEntity {

    /** 内部数字主键，由雪花算法生成。 */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属用户数字 ID。 */
    private Long userId;

    /** 密码哈希；允许为空。 */
    private String password;

    /** 密码过期时间，秒级时间戳。 */
    private Long passwordExpiredTime;

    /** 账号锁定截止时间，秒级时间戳。 */
    private Long accountLockedDeadline;

    /** 凭据是否启用。 */
    private boolean enabled;

    /** 备注。 */
    private String remark;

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

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public Long getPasswordExpiredTime() {
        return passwordExpiredTime;
    }

    public void setPasswordExpiredTime(Long passwordExpiredTime) {
        this.passwordExpiredTime = passwordExpiredTime;
    }

    public Long getAccountLockedDeadline() {
        return accountLockedDeadline;
    }

    public void setAccountLockedDeadline(Long accountLockedDeadline) {
        this.accountLockedDeadline = accountLockedDeadline;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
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
