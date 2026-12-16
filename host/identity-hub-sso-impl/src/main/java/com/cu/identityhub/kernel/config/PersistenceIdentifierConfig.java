package com.cu.identityhub.kernel.config;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import java.util.Arrays;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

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
     * <p>prod 环境下 worker/datacenter 未显式配置（缺失或空白）直接启动失败：
     * 多实例共用默认值 1/1 会在同一毫秒生成重复主键，静默放行比启动失败更危险。</p>
     *
     * @param environment 宿主环境，提供持久化标识配置与当前激活 profile
     * @return 雪花 ID 生成器
     * @throws IllegalStateException prod 环境未显式配置 worker/datacenter 时抛出
     */
    @Bean
    public SnowflakeIdGenerator snowflakeIdGenerator(Environment environment) {
        String worker = environment.getProperty("identity-hub.persistence.worker-id");
        String datacenter = environment.getProperty("identity-hub.persistence.datacenter-id");
        boolean prod = Arrays.stream(environment.getActiveProfiles()).anyMatch("prod"::equals);
        if (prod && (isBlank(worker) || isBlank(datacenter))) {
            throw new IllegalStateException("prod 环境必须显式配置 IDENTITY_HUB_SNOWFLAKE_WORKER_ID"
                    + " 与 IDENTITY_HUB_SNOWFLAKE_DATACENTER_ID（每实例唯一），禁止使用默认 1/1");
        }
        long workerId = isBlank(worker) ? 1L : Long.parseLong(worker.trim());
        long datacenterId = isBlank(datacenter) ? 1L : Long.parseLong(datacenter.trim());
        return new SnowflakeIdGenerator(workerId, datacenterId);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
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
