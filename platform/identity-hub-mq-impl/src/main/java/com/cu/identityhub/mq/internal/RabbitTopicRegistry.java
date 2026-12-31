package com.cu.identityhub.mq.internal;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * RabbitMQ 已声明主题注册表：发布前确认本实例已为该主题声明队列与绑定。
 *
 * <p>broker 的 basic.return 与 publisher confirm 可能异步到达，单靠返回回调无法在
 * 发送线程上稳定判定不可路由。本注册表覆盖「主题未注册」这一常见配置错误；运行期
 * 队列被删除仍由返回回调记录告警。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
final class RabbitTopicRegistry {

    /** 已声明并绑定的主题。 */
    private final Set<String> topics = ConcurrentHashMap.newKeySet();

    /**
     * 记录一个已声明主题。
     *
     * @param topic 消息主题
     */
    void register(String topic) {
        topics.add(topic);
    }

    /**
     * 判断主题是否已在本实例声明。
     *
     * @param topic 消息主题
     * @return 已声明返回 true
     */
    boolean isRegistered(String topic) {
        return topics.contains(topic);
    }

    /**
     * 返回本实例已声明的主题快照。
     *
     * @return 主题集合
     */
    Set<String> topics() {
        return Set.copyOf(topics);
    }
}
