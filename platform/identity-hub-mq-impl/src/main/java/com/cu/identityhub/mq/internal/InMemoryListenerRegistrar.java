package com.cu.identityhub.mq.internal;

import com.cu.identityhub.mq.MessageListener;
import org.springframework.beans.factory.SmartInitializingSingleton;

import java.util.List;

/**
 * 进程内监听器注册器：在全部单例创建后一次性注册，重复主题由实现层拒绝。
 *
 * @author kewen
 * @since 2026-12-14
 */
final class InMemoryListenerRegistrar implements SmartInitializingSingleton {

    /** 进程内消息实现。 */
    private final InMemoryMessageBroker broker;

    /** 监听器列表。 */
    private final List<MessageListener<?>> listeners;

    /**
     * 创建注册器。
     *
     * @param broker    进程内消息实现
     * @param listeners 监听器列表
     */
    InMemoryListenerRegistrar(InMemoryMessageBroker broker, List<MessageListener<?>> listeners) {
        this.broker = broker;
        this.listeners = List.copyOf(listeners);
    }

    @Override
    public void afterSingletonsInstantiated() {
        broker.start(listeners);
    }
}
