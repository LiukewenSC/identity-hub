package com.cu.identityhub.mq.internal;

import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.List;

/**
 * 进程内实现的共享契约测试。
 *
 * @author kewen
 * @since 2026-12-14
 */
class InMemoryMqContractTest extends MqContractTest {

    private static final String TOPIC = "test.contract.inmemory.v1";
    private static final int MAX_BYTES = 1_024;

    @Override
    protected void withHarness(HarnessTest test) throws Exception {
        RecordingListener listener = new RecordingListener(TOPIC);
        MqProperties.InMemory properties = new MqProperties.InMemory();
        properties.setCapacity(10);
        properties.setWorkerThreads(1);
        properties.setDrainTimeout(Duration.ofSeconds(1));
        InMemoryMessageBroker broker = new InMemoryMessageBroker(
                new MqMessageCodec(new ObjectMapper(), MAX_BYTES), properties);
        broker.start(List.of(listener));
        try {
            test.run(broker, listener);
        } finally {
            broker.close();
        }
    }
}
