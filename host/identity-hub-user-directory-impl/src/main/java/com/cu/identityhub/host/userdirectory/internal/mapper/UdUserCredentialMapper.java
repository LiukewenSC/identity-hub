package com.cu.identityhub.host.userdirectory.internal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cu.identityhub.host.userdirectory.internal.entity.UdUserCredentialEntity;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;

/**
 * ud_user_credential 表的 Mapper：通用 CRUD 由 BaseMapper 提供，
 * 密码和启用状态写入使用 MySQL upsert 保留原子语义。
 *
 * @author kewen
 * @since 2026-12-09
 */
public interface UdUserCredentialMapper extends BaseMapper<UdUserCredentialEntity> {

    /**
     * 写入密码哈希；已有凭据时只更新密码和更新时间，不改变启用状态。
     *
     * @param id         雪花主键
     * @param userId     用户数字 ID
     * @param password   密码哈希
     * @param createTime 创建时间，毫秒
     * @param updateTime 更新时间，毫秒
     * @return 影响行数
     */
    @Insert("""
            INSERT INTO ud_user_credential
              (id, user_id, password, enabled, create_time, update_time)
            VALUES
              (#{id}, #{userId}, #{password}, 1, #{createTime}, #{updateTime}) AS new
            ON DUPLICATE KEY UPDATE
              password = new.password,
              update_time = new.update_time
            """)
    int upsertPassword(@Param("id") long id,
                       @Param("userId") long userId,
                       @Param("password") String password,
                       @Param("createTime") long createTime,
                       @Param("updateTime") long updateTime);

    /**
     * 写入凭据启用状态；已有凭据时只更新启用状态和更新时间。
     *
     * @param id         雪花主键
     * @param userId     用户数字 ID
     * @param enabled    是否启用
     * @param createTime 创建时间，毫秒
     * @param updateTime 更新时间，毫秒
     * @return 影响行数
     */
    @Insert("""
            INSERT INTO ud_user_credential
              (id, user_id, password, enabled, create_time, update_time)
            VALUES
              (#{id}, #{userId}, NULL, #{enabled}, #{createTime}, #{updateTime}) AS new
            ON DUPLICATE KEY UPDATE
              enabled = new.enabled,
              update_time = new.update_time
            """)
    int upsertEnabled(@Param("id") long id,
                      @Param("userId") long userId,
                      @Param("enabled") boolean enabled,
                      @Param("createTime") long createTime,
                      @Param("updateTime") long updateTime);
}
