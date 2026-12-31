package com.cu.identityhub.mq.internal;

import com.cu.identityhub.mq.MessageListener;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证测试监听器不会进入生产装配，且只存在于测试类路径。
 *
 * @author kewen
 * @since 2026-12-14
 */
class MqProductionIsolationTest {

    @Test
    void doesNotRegisterTestListenersByDefault() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MqConfiguration.class))
                .withBean(ObjectMapper.class, ObjectMapper::new)
                .withPropertyValues("identity-hub.mq.provider=inmemory")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBeansOfType(MessageListener.class)).isEmpty();
                });
    }

    @Test
    void testListenerLivesInTestClasses() {
        String location = RecordingTestListener.class.getProtectionDomain()
                .getCodeSource().getLocation().getPath();

        assertThat(location).contains("test-classes");
    }
}
