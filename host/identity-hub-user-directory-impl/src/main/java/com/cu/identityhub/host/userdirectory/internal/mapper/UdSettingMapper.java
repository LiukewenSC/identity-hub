package com.cu.identityhub.host.userdirectory.internal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cu.identityhub.host.userdirectory.internal.entity.UdSettingEntity;
import org.apache.ibatis.annotations.Insert;

/**
 * ud_setting 表的 Mapper：通用 CRUD 由 BaseMapper 提供，
 * upsert 使用 MySQL 的 ON DUPLICATE KEY UPDATE 语义保留原子写入。
 *
 * @author kewen
 * @since 2026-12-12
 */
public interface UdSettingMapper extends BaseMapper<UdSettingEntity> {

    /**
     * 按键写入或覆盖设置值。
     *
     * @param entity 设置键值
     * @return 影响行数
     */
    @Insert("""
            INSERT INTO ud_setting
              (id, setting_key, setting_value, create_time, update_time)
            VALUES
              (#{id}, #{settingKey}, #{settingValue}, #{createTime}, #{updateTime}) AS new
            ON DUPLICATE KEY UPDATE
              setting_value = new.setting_value,
              update_time = new.update_time
            """)
    int upsert(UdSettingEntity entity);
}
