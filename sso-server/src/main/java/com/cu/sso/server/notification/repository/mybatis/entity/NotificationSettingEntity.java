package com.cu.sso.server.notification.repository.mybatis.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * notification_setting 键值表的 MyBatis-Plus 实体。
 *
 * @author kewen
 * @since 2026-12-09
 */
@TableName("notification_setting")
public class NotificationSettingEntity {

    /** 设置键。 */
    @TableId(value = "setting_key", type = IdType.INPUT)
    private String settingKey;

    /** 设置值。 */
    private String settingValue;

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
}
