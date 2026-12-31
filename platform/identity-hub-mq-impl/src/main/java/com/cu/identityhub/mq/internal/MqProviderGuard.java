package com.cu.identityhub.mq.internal;

import com.cu.identityhub.mq.MessagePublisher;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ObjectProvider;

/**
 * 消息装配守卫：确保 provider 已配置且有对应的发送实现，避免条件装配不匹配时静默启动。
 *
 * @author kewen
 * @since 2026-12-14
 */
final class MqProviderGuard implements InitializingBean {

    /** 消息配置。 */
    private final MqProperties properties;

    /** 发送实现提供者。 */
    private final ObjectProvider<MessagePublisher> publishers;

    /**
     * 创建守卫。
     *
     * @param properties 消息配置
     * @param publishers 发送实现提供者
     */
    MqProviderGuard(MqProperties properties, ObjectProvider<MessagePublisher> publishers) {
        this.properties = properties;
        this.publishers = publishers;
    }

    @Override
    public void afterPropertiesSet() {
        MqProvider provider = properties.getProvider();
        if (provider == null) {
            throw new IllegalStateException("identity-hub.mq.provider is required");
        }
        if (publishers.getIfAvailable() == null) {
            throw new IllegalStateException(
                    "No message publisher configured for provider: " + provider);
        }
    }
}
