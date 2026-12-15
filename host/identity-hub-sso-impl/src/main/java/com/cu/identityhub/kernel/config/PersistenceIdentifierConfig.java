package com.cu.identityhub.kernel.config;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 雪花主键生成器配置：多实例部署时必须为每个实例分配不同的
 * worker/datacenter 标识，避免同一毫秒内生成重复主键。
 *
 * <p>生成器本身以 Bean 暴露供审计事件 ID 等共用同一实例；
 * MyBatis 的 {@link IdentifierGenerator} 只是适配层，不得另建生成器。</p>
 *
 * @author kewen
 * @since 2026-12-09
 */
@Configuration
public class PersistenceIdentifierConfig {

    /**
     * 创建雪花 ID 生成器，供 MyBatis 主键与审计事件 ID 共用同一实例。
     *
     * @param workerId     工作节点标识
     * @param datacenterId 数据中心标识
     * @return 雪花 ID 生成器
     */
    @Bean
    public SnowflakeIdGenerator snowflakeIdGenerator(
            @Value("${identity-hub.persistence.worker-id:1}") long workerId,
            @Value("${identity-hub.persistence.datacenter-id:1}") long datacenterId) {
        return new SnowflakeIdGenerator(workerId, datacenterId);
    }

    /**
     * 创建 MyBatis-Plus 使用的雪花主键生成器。
     *
     * @param generator 共享雪花 ID 生成器
     * @return 标识生成器
     */
    @Bean
    public IdentifierGenerator identifierGenerator(SnowflakeIdGenerator generator) {
        return entity -> generator.nextId();
    }
}
