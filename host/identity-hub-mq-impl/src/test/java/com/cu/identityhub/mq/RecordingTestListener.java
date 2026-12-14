package com.cu.identityhub.mq;

import com.cu.identityhub.core.mq.InboundMessage;
import com.cu.identityhub.core.mq.MessageListener;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * 测试用监听器：只存在于测试源码，由测试配置显式注册。
 *
 * @author kewen
 * @since 2026-12-14
 */
final class RecordingTestListener implements MessageListener<RecordingTestListener.Payload> {

    /** 测试主题。 */
    static final String TOPIC = "test.recording.v1";

    /** 已接收消息。 */
    private final BlockingQueue<InboundMessage<Payload>> received = new LinkedBlockingQueue<>();

    @Override
    public String topic() {
        return TOPIC;
    }

    @Override
    public Class<Payload> payloadType() {
        return Payload.class;
    }

    @Override
    public void onMessage(InboundMessage<Payload> message) {
        received.add(message);
    }

    /**
     * 等待一条消息。
     *
     * @return 消息；超时返回 null
     * @throws InterruptedException 等待被中断
     */
    InboundMessage<Payload> await() throws InterruptedException {
        return received.poll(10, TimeUnit.SECONDS);
    }

    /**
     * 测试载荷。
     *
     * @param value 值
     */
    record Payload(String value) {
    }
}
