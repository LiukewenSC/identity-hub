package com.cu.sso.plugin.sms;

import java.util.Optional;

/**
 * 短信验证码挑战的私有状态仓储：建表、覆盖写入、读取、尝试次数累加、
 * 一次性消费与手机号/实例维度的发送次数统计。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface SmsCodeChallengeRepository {

    /** 建立插件私有表与索引；宿主初始化完成后调用。 */
    void initializeSchema();

    /** 按轨迹写入挑战；已存在时覆盖旧验证码并重置尝试次数与消费标记。 */
    void saveOrReplace(SmsCodeChallenge challenge);

    /** 按轨迹读取挑战；不存在返回空。 */
    Optional<SmsCodeChallenge> findByTraceId(String traceId);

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

    /** 返回该手机号最近一次发送时间；没有记录时返回 0。 */
    long latestSentAtByPhone(String phone);

    /** 统计指定实例中该手机号自指定时间以来成功创建的发送次数。 */
    long countByPhoneSince(String authenticationPluginInstanceId, String phone, long since);

    /** 统计指定实例自指定时间以来成功创建的发送次数。 */
    long countSince(String authenticationPluginInstanceId, long since);
}
