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
 * @author kewen
 * @since 2026-12-09
 */
@Configuration
public class PersistenceIdentifierConfig {

    /**
     * 创建 MyBatis-Plus 使用的雪花主键生成器。
     *
     * @param workerId     工作节点标识
     * @param datacenterId 数据中心标识
     * @return 雪花主键生成器
     */
    @Bean
    public IdentifierGenerator identifierGenerator(
            @Value("${identity-hub.persistence.worker-id:1}") long workerId,
            @Value("${identity-hub.persistence.datacenter-id:1}") long datacenterId) {
        SnowflakeIdGenerator generator = new SnowflakeIdGenerator(workerId, datacenterId);
        return entity -> generator.nextId();
    }
}
