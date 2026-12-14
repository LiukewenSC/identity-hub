package com.cu.identityhub.host.audit.internal.repository;

import com.cu.identityhub.host.audit.internal.config.AuditProperties;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ObjectProvider;

/**
 * 审计仓储装配守卫：配置了某个 provider 却没有对应实现时拒绝启动，避免静默不落库。
 *
 * @author kewen
 * @since 2026-12-14
 */
public class AuditRepositoryGuard implements InitializingBean {

    /** 审计配置。 */
    private final AuditProperties properties;

    /** 当前可用的仓储实现。 */
    private final ObjectProvider<AuditRepository> repositories;

    /**
     * 创建守卫。
     *
     * @param properties   审计配置
     * @param repositories 仓储实现提供者
     */
    public AuditRepositoryGuard(AuditProperties properties,
                                ObjectProvider<AuditRepository> repositories) {
        this.properties = properties;
        this.repositories = repositories;
    }

    @Override
    public void afterPropertiesSet() {
        if (repositories.getIfAvailable() == null) {
            throw new IllegalStateException(
                    "No audit repository implementation configured for provider: "
                            + properties.getRepository());
        }
    }
}
