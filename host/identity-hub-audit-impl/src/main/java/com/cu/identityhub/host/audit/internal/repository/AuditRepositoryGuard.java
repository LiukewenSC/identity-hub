package com.cu.identityhub.host.audit.internal.repository;

import com.cu.identityhub.host.audit.internal.config.AuditProperties;
import com.cu.identityhub.host.audit.internal.config.AuditRepositoryProvider;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ObjectProvider;

/**
 * 审计仓储装配守卫：按配置模式校验已装配实现与所选模式一致，不一致时拒绝启动。
 *
 * <p>已落地实现按模式匹配：{@code mysql} 对 MySQL 实现、{@code elasticsearch} 对 ES 实现；
 * 其余模式在对应实现落地前一律拒绝，存在其他模式的实现不构成匹配。</p>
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
        AuditRepository repository = repositories.getIfAvailable();
        AuditRepositoryProvider provider = properties.getRepository();
        boolean matched = provider != null && switch (provider) {
            case MYSQL -> repository instanceof MybatisAuditRepository;
            case ELASTICSEARCH -> repository instanceof ElasticsearchAuditRepository;
            // SLS 尚未实现落地：任何已装配实现都不构成匹配，明确拒绝而非静默替代
            case SLS -> false;
        };
        if (!matched) {
            throw new IllegalStateException(
                    "No audit repository implementation configured for provider: "
                            + provider
                            + "; legal values: "
                            + java.util.Arrays.stream(AuditRepositoryProvider.values())
                                    .map(Enum::name)
                                    .collect(java.util.stream.Collectors.joining(", "))
                            + "; implemented values: MYSQL, ELASTICSEARCH");
        }
    }
}
