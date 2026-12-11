package com.cu.identityhub.plugin.authentication.emailcode;

import java.util.Optional;

/**
 * 邮箱验证码挑战的 scoped cache Store：覆盖写入、读取、尝试次数累加与一次性消费。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface EmailCodeChallengeStore {

    /** 按轨迹写入挑战；已存在时覆盖旧验证码并重置尝试次数与消费标记。 */
    void saveOrReplace(EmailCodeChallenge challenge);

    /** 按轨迹读取挑战；不存在返回空。 */
    Optional<EmailCodeChallenge> findByTraceId(String traceId);

    /**
     * 原子累加失败次数；达到上限时同时写入消费标记。
     *
     * @return 1 表示更新成功，0 表示不存在、已消费或已过期
     */
    int incrementAttempts(String traceId, int maxAttempts, long now);

    /**
     * 原子消费挑战：仅未消费且未过期时成功。
     *
     * @return 1 表示消费成功，0 表示不存在、已消费或已过期
     */
    int consume(String traceId, long now);

    /** 删除指定轨迹的挑战，用于发送失败后的清理。 */
    void deleteByTraceId(String traceId);
}
