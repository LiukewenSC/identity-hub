package com.cu.identityhub.core.mq;

import java.util.regex.Pattern;

/**
 * 消息主题校验：约束主题只使用小写分段并以版本段结尾。
 *
 * <p>主题同时用于生成队列与死信队列名称，是发送方与消费方之间的稳定契约。
 * 结构或载荷不兼容时应使用新版本主题，而不是复用旧主题。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
public final class TopicNames {

    /** 主题最大长度。 */
    private static final int MAX_LENGTH = 200;

    /** 单个小写分段的格式。 */
    private static final Pattern SEGMENT = Pattern.compile("[a-z0-9]+");

    /** 版本段的格式。 */
    private static final Pattern VERSION = Pattern.compile("v[0-9]+");

    private TopicNames() {
    }

    /**
     * 校验主题并返回原值。
     *
     * <p>合法主题由 {@code .} 或 {@code -} 分隔的小写字母数字段组成，
     * 至少包含两个段，最后一段必须是 {@code v} 加数字的版本段，
     * 例如 {@code audit.login.v1}。</p>
     *
     * @param topic 待校验主题
     * @return 校验通过的主题
     * @throws IllegalArgumentException 主题为空、过长、含空段、非法字符或缺少版本段时抛出
     */
    public static String requireValid(String topic) {
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("topic is required");
        }
        if (topic.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("topic is too long: " + topic.length());
        }
        String[] segments = topic.split("[.-]", -1);
        if (segments.length < 2) {
            throw new IllegalArgumentException("topic must contain at least two segments: " + topic);
        }
        for (String segment : segments) {
            if (!SEGMENT.matcher(segment).matches()) {
                throw new IllegalArgumentException("Invalid topic segment: " + topic);
            }
        }
        if (!VERSION.matcher(segments[segments.length - 1]).matches()) {
            throw new IllegalArgumentException("Topic must end with a version segment: " + topic);
        }
        return topic;
    }
}
