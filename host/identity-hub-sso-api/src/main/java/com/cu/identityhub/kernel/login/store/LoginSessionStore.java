package com.cu.identityhub.kernel.login.store;

import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.kernel.login.domain.LoginSession;
import java.util.Optional;

/**
 * 登录会话存储契约：按会话 ID 存取并支持按用户批量失效（账号停用/锁定/改密时撤销）。
 * 更新走 revision CAS：读取返回的 revision 必须原样传回，冲突时由调用方有界重读重放，
 * 禁止无版本覆盖，避免并发登录互相冲掉对方写入的认证来源。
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
     * @return 会话值及其 revision；不存在、已过期或已撤销时返回空
     */
    Optional<CacheEntry<LoginSession>> findById(String sessionId);

    /**
     * 仅当 revision 匹配时更新会话；已撤销的会话会被删除而不是写回。
     *
     * @param session  登录会话（调用方已在读取快照上完成修改）
     * @param revision 读取时返回的 revision
     * @return 替换成功返回 true；不存在、已过期、已撤销或 revision 不匹配返回 false
     */
    boolean update(LoginSession session, String revision);

    /**
     * 仅当 revision 匹配时刷新会话的活跃时间与过期时间（调用方先改好快照字段）。
     *
     * @param session  已改好 touchTime/expiresAt 的会话快照
     * @param revision 读取时返回的 revision
     * @return 替换成功返回 true；不存在、已过期、已撤销或 revision 不匹配返回 false
     */
    boolean touch(LoginSession session, String revision);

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
