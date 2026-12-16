package com.cu.identityhub.plugin.authentication.smscode;

import java.util.Optional;

/**
 * 短信验证码挑战的 scoped cache Store：覆盖写入、读取、尝试次数累加、
 * 一次性消费与手机号/实例维度的发送次数统计。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface SmsCodeChallengeStore {

    /** 按轨迹写入挑战；已存在时覆盖旧验证码并重置尝试次数与消费标记。 */
    void saveOrReplace(SmsCodeChallenge challenge);

    /** 按轨迹读取挑战；不存在返回空。 */
    Optional<SmsCodeChallenge> findByTraceId(String traceId);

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

    /** 返回该手机号最近一次发送时间；没有记录时返回 0。 */
    long latestSentAtByPhone(String phone);

    /** 统计指定实例中该手机号自指定时间以来成功发送的次数。 */
    long countByPhoneSince(String authenticationPluginInstanceId, String phone, long since);

    /** 统计指定实例自指定时间以来成功发送的次数。 */
    long countSince(String authenticationPluginInstanceId, long since);

    /** 记录一次成功发送，用于手机号与实例维度的限流计数。 */
    void recordSend(String authenticationPluginInstanceId, String phone, long now);

    /**
     * 读取某手机号在失败窗口内的校验失败次数。
     * 默认实现返回 0，供未实现目的地窗口的测试替身沿用既有契约；真实缓存实现必须覆写。
     *
     * @param phone 规范化手机号
     * @return 窗口内失败次数；无记录时为 0
     */
    default long failureCountByPhone(String phone) {
        return 0;
    }

    /**
     * 原子累加某手机号的窗口失败计数，窗口自首次失败起固定 1 小时过期。
     * 默认实现不计数，仅供未实现目的地窗口的测试替身沿用既有契约；真实缓存实现必须覆写。
     *
     * @param phone 规范化手机号
     * @param now 当前秒级时间戳
     * @return 累加后的窗口失败次数
     */
    default long incrementFailuresByPhone(String phone, long now) {
        return failureCountByPhone(phone);
    }

    /**
     * 清除某手机号的窗口失败计数，验证码校验成功后调用。
     * 默认实现不做任何清理，仅供未实现目的地窗口的测试替身沿用既有契约；真实缓存实现必须覆写。
     *
     * @param phone 规范化手机号
     */
    default void clearFailuresByPhone(String phone) {
    }
}
