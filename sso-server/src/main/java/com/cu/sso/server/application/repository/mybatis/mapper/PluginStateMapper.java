package com.cu.sso.server.application.repository.mybatis.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cu.sso.server.application.repository.mybatis.entity.PluginStateEntity;
import org.apache.ibatis.annotations.Insert;

/**
 * plugin_state 表的 Mapper：按键读取由 BaseMapper 提供，
 * 写入使用 MySQL 的 INSERT IGNORE 与 ON DUPLICATE KEY UPDATE 保证原子语义。
 *
 * @author kewen
 * @since 2026-12-09
 */
public interface PluginStateMapper extends BaseMapper<PluginStateEntity> {

    /**
     * 仅当 plugin_id + state_scope + state_key 不存在时插入。
     *
     * @param entity 状态行
     * @return 插入返回 1；已存在返回 0
     */
    @Insert("""
            INSERT IGNORE INTO plugin_state
              (id, plugin_id, state_scope, state_key, state_value, create_time, update_time)
            VALUES
              (#{id}, #{pluginId}, #{stateScope}, #{stateKey}, #{stateValue}, #{createTime}, #{updateTime})
            """)
    int insertIgnore(PluginStateEntity entity);

    /**
     * 按键写入或覆盖状态值。
     *
     * @param entity 状态行
     * @return 影响行数
     */
    @Insert("""
            INSERT INTO plugin_state
              (id, plugin_id, state_scope, state_key, state_value, create_time, update_time)
            VALUES
              (#{id}, #{pluginId}, #{stateScope}, #{stateKey}, #{stateValue}, #{createTime}, #{updateTime}) AS new
            ON DUPLICATE KEY UPDATE
              state_value = new.state_value,
              update_time = new.update_time
            """)
    int upsert(PluginStateEntity entity);
}
