package com.cu.sso.plugin.email;

import java.util.Optional;

/**
 * 邮箱验证码挑战的私有状态仓储：建表、覆盖写入、读取、尝试次数累加与一次性消费。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface EmailCodeChallengeRepository {

    /** 建立插件私有表与索引；宿主初始化完成后调用。 */
    void initializeSchema();

    /** 按轨迹写入挑战；已存在时覆盖旧验证码并重置尝试次数与消费标记。 */
    void saveOrReplace(EmailCodeChallenge challenge);

    /** 按轨迹读取挑战；不存在返回空。 */
    Optional<EmailCodeChallenge> findByTraceId(String traceId);

    /**
     * 原子累加失败次数；达到上限时同时写入消费标记。
     *
     * @return 受影响行数
     */
    int incrementAttempts(String traceId, int maxAttempts, long now);

    /**
     * 原子消费挑战：仅未消费且未过期时成功。
     *
     * @return 受影响行数，1 表示消费成功
     */
    int consume(String traceId, long now);

    /** 删除指定轨迹的挑战，用于发送失败后的清理。 */
    void deleteByTraceId(String traceId);
}
