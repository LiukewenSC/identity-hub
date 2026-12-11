package com.cu.identityhub.host.notification.internal.repository.mybatis.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cu.identityhub.host.notification.internal.entity.NotificationSettingEntity;
import org.apache.ibatis.annotations.Insert;

/**
 * notification_setting 键值表的 Mapper：BaseMapper 提供按键读取和删除，
 * upsert 使用 MySQL 的 ON DUPLICATE KEY UPDATE 语义保留原子写入。
 *
 * @author kewen
 * @since 2026-12-09
 */
public interface NotificationSettingMapper extends BaseMapper<NotificationSettingEntity> {

    /**
     * 按键写入或覆盖设置值。
     *
     * @param entity 设置键值
     * @return 影响行数
     */
    @Insert("""
            INSERT INTO notification_setting
              (id, setting_key, setting_value, create_time, update_time)
            VALUES
              (#{id}, #{settingKey}, #{settingValue}, #{createTime}, #{updateTime}) AS new
            ON DUPLICATE KEY UPDATE
              setting_value = new.setting_value,
              update_time = new.update_time
            """)
    int upsert(NotificationSettingEntity entity);
}
