package com.cu.identityhub.host.userdirectory.internal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * ud_setting 表的 MyBatis-Plus 实体，只在 user-directory 内部使用。
 *
 * @author kewen
 * @since 2026-12-12
 */
@TableName("ud_setting")
public class UdSettingEntity {

    /** 内部数字主键，由雪花算法生成。 */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /** 设置键，全局唯一，如 user.password.regex。 */
    private String settingKey;

    /** 设置值，文本形式；数值型配置由业务服务解析。 */
    private String settingValue;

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

    public String getSettingKey() {
        return settingKey;
    }

    public void setSettingKey(String settingKey) {
        this.settingKey = settingKey;
    }

    public String getSettingValue() {
        return settingValue;
    }

    public void setSettingValue(String settingValue) {
        this.settingValue = settingValue;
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
