package com.cu.identityhub.host.userdirectory.internal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * ud_user 表的 MyBatis-Plus 实体，只在 user-directory 内部使用。
 *
 * @author kewen
 * @since 2026-12-09
 */
@TableName("ud_user")
public class UdUserEntity {

    /** 内部数字主键，由雪花算法生成。 */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /** 稳定工号。 */
    private String employeeNo;

    /** 用户名。 */
    private String username;

    /** 姓名。 */
    private String name;

    /** 昵称。 */
    private String nickName;

    /** 邮箱。 */
    private String email;

    /** 手机号。 */
    private String phone;

    /** 性别。 */
    private Integer gender;

    /** 是否启用。 */
    private boolean enabled;

    /** 是否锁定。 */
    private boolean locked;

    /** 是否归档。 */
    private boolean archived;

    /** 头像文件 ID，可为空（引用完整性由用户域服务校验）。 */
    private Long avatarFileId;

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

    public String getEmployeeNo() {
        return employeeNo;
    }

    public void setEmployeeNo(String employeeNo) {
        this.employeeNo = employeeNo;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getNickName() {
        return nickName;
    }

    public void setNickName(String nickName) {
        this.nickName = nickName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public Integer getGender() {
        return gender;
    }

    public void setGender(Integer gender) {
        this.gender = gender;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isLocked() {
        return locked;
    }

    public void setLocked(boolean locked) {
        this.locked = locked;
    }

    public boolean isArchived() {
        return archived;
    }

    public void setArchived(boolean archived) {
        this.archived = archived;
    }

    public Long getAvatarFileId() {
        return avatarFileId;
    }

    public void setAvatarFileId(Long avatarFileId) {
        this.avatarFileId = avatarFileId;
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
