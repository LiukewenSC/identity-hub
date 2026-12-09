package com.cu.sso.server.notification.repository.mybatis.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cu.sso.server.notification.repository.mybatis.entity.NotificationSettingEntity;
import org.apache.ibatis.annotations.Insert;

/**
 * notification_setting 键值表的 Mapper：BaseMapper 提供按键读取和删除，
 * upsert 使用 SQLite 的 ON CONFLICT 语义保留原子写入。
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
            INSERT INTO notification_setting (setting_key, setting_value)
            VALUES (#{settingKey}, #{settingValue})
            ON CONFLICT(setting_key) DO UPDATE SET setting_value = excluded.setting_value
            """)
    int upsert(NotificationSettingEntity entity);
}
