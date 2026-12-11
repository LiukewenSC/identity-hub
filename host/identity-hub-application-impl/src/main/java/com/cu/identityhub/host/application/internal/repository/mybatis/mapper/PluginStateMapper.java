package com.cu.identityhub.host.application.internal.repository.mybatis.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cu.identityhub.host.application.internal.entity.PluginStateEntity;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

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

    /**
     * 以当前状态值作为乐观锁执行替换。
     *
     * @param pluginId 插件标识
     * @param scope 作用域
     * @param stateKey 状态键
     * @param expectedValue 期望的当前值
     * @param newValue 新状态值
     * @param updateTime 更新时间，毫秒
     * @return 影响行数；0 表示当前值已被修改
     */
    // WHERE 里带 state_value 是乐观锁：只有期望值仍匹配才更新，避免多实例后写覆盖先写。
    @Update("""
            UPDATE plugin_state
            SET state_value = #{newValue}, update_time = #{updateTime}
            WHERE plugin_id = #{pluginId}
              AND state_scope = #{scope}
              AND state_key = #{stateKey}
              AND state_value = #{expectedValue}
            """)
    int compareAndSet(@Param("pluginId") String pluginId,
                      @Param("scope") String scope,
                      @Param("stateKey") String stateKey,
                      @Param("expectedValue") String expectedValue,
                      @Param("newValue") String newValue,
                      @Param("updateTime") long updateTime);
}
