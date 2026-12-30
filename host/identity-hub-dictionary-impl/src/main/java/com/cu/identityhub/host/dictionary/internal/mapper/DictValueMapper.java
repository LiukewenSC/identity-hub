package com.cu.identityhub.host.dictionary.internal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cu.identityhub.host.dictionary.internal.entity.DictValueEntity;
import org.apache.ibatis.annotations.Insert;

/**
 * dict_value 表 Mapper：CRUD 由 BaseMapper 提供，覆盖写入使用 MySQL 原子 upsert。
 *
 * @author kewen
 * @since 2026-12-30
 */
public interface DictValueMapper extends BaseMapper<DictValueEntity> {

    /**
     * 按唯一键 (dict_id, target_id) 原子写入或覆盖目标值，保留原主键与创建时间。
     *
     * @param entity 待写入值实体
     * @return 影响行数
     */
    @Insert("""
            INSERT INTO dict_value
              (id, dict_id, target_id, target_value, create_time, update_time)
            VALUES
              (#{id}, #{dictId}, #{targetId}, #{targetValue}, #{createTime}, #{updateTime}) AS new
            ON DUPLICATE KEY UPDATE
              target_value = new.target_value,
              update_time = new.update_time
            """)
    int upsert(DictValueEntity entity);
}
