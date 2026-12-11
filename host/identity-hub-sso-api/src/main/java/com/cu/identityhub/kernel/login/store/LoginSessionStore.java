package com.cu.identityhub.kernel.login.store;

import com.cu.identityhub.kernel.login.domain.LoginSession;
import java.util.Optional;

/**
 * 登录会话存储契约：按会话 ID 存取并支持按用户批量失效（账号停用/锁定/改密时撤销）。
 *
 * @author kewen
 * @since 2026-12-11
 */
public interface LoginSessionStore {

    /**
     * 写入新会话。
     *
     * @param session 登录会话
     */
    void save(LoginSession session);

    /**
     * 按会话 ID 查询未过期且未撤销的会话。
     *
     * @param sessionId 会话 ID
     * @return 会话；不存在、已过期或已撤销时返回空
     */
    Optional<LoginSession> findById(String sessionId);

    /**
     * 更新会话；已撤销的会话会被删除而不是写回。
     *
     * @param session 登录会话
     */
    void update(LoginSession session);

    /**
     * 刷新最近活跃时间并顺延过期时间。
     *
     * @param sessionId    会话 ID
     * @param newExpiresAt 新的绝对过期时间（epoch 秒）
     */
    void touch(String sessionId, long newExpiresAt);

    /**
     * 删除会话。
     *
     * @param sessionId 会话 ID
     */
    void deleteById(String sessionId);

    /**
     * 使该用户现存会话全部失效。
     *
     * @param userId 用户数字 ID
     */
    void revokeAllForUser(long userId);

    /**
     * 判断会话是否已被按用户批量撤销。
     *
     * @param session 登录会话
     * @return 是否已撤销
     */
    boolean isRevoked(LoginSession session);
}
