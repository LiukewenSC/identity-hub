package com.example.logindemo.repository;

import com.example.logindemo.model.LoginSession;

import java.util.Optional;

/**
 * 登录会话仓储：login_session 表的读写与续期。
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface LoginSessionRepository {

    /** 插入新的登录会话。 */
    void save(LoginSession session);

    /** 按会话 ID 查询；不存在返回空 Optional。 */
    Optional<LoginSession> findById(String sessionId);

    /** 更新会话的全部可变字段。 */
    void update(LoginSession session);

    /** 删除会话（登出）。 */
    void deleteById(String sessionId);

    /** 刷新最近活跃时间并把过期时间顺延到 newExpiresAt。 */
    void touch(String sessionId, long newExpiresAt);
}
