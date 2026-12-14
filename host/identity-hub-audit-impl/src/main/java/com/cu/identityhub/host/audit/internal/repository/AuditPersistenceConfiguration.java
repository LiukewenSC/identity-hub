package com.cu.identityhub.host.audit.internal.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cu.identityhub.host.audit.internal.config.AuditProperties;
import com.cu.identityhub.host.audit.internal.repository.mapper.AuditEventMapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MySQL 审计持久化装配：只在 {@code identity-hub.audit.repository=mysql} 时注册仓储实现。
 *
 * @author kewen
 * @since 2026-12-14
 */
@Configuration(proxyBeanMethods = false)
@MapperScan(basePackages = "com.cu.identityhub.host.audit.internal.repository.mapper",
        markerInterface = BaseMapper.class)
@ConditionalOnProperty(prefix = "identity-hub.audit", name = "repository", havingValue = "mysql")
public class AuditPersistenceConfiguration {

    /**
     * 创建 MySQL 审计仓储。
     *
     * @param mapper     审计事件 Mapper
     * @param properties 审计配置
     * @return 审计仓储
     */
    @Bean
    public AuditRepository auditRepository(AuditEventMapper mapper, AuditProperties properties) {
        return new MybatisAuditRepository(mapper, properties);
    }
}
