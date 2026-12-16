package com.cu.identityhub.host.audit.internal.repository;

import com.cu.identityhub.host.audit.AuditEventView;
import com.cu.identityhub.host.audit.AuditPage;
import com.cu.identityhub.host.audit.AuditQuery;
import com.cu.identityhub.host.audit.internal.config.AuditProperties;
import com.cu.identityhub.host.audit.internal.config.AuditRepositoryProvider;
import com.cu.identityhub.host.audit.internal.model.AuditEventPayload;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证存储守卫按配置模式校验实现匹配：模式与实现类型不一致时拒绝启动。
 *
 * @author kewen
 * @since 2026-12-15
 */
class AuditRepositoryGuardTest {

    @Test
    void acceptsMysqlProviderWithMybatisImplementation() {
        AuditRepositoryGuard guard = guard(AuditRepositoryProvider.MYSQL,
                new MybatisAuditRepository(null));

        assertThatCode(guard::afterPropertiesSet).doesNotThrowAnyException();
    }

    @Test
    void rejectsMysqlProviderWithoutImplementation() {
        AuditRepositoryGuard guard = guard(AuditRepositoryProvider.MYSQL, null);

        assertThatThrownBy(guard::afterPropertiesSet)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("provider: MYSQL")
                .hasMessageContaining("legal values: MYSQL, ELASTICSEARCH, SLS");
    }

    @Test
    void rejectsMysqlProviderWithForeignImplementation() {
        AuditRepositoryGuard guard = guard(AuditRepositoryProvider.MYSQL, new ForeignRepository());

        assertThatThrownBy(guard::afterPropertiesSet)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("provider: MYSQL");
    }

    @Test
    void acceptsElasticsearchProviderWithElasticsearchImplementation() {
        AuditRepositoryGuard guard = guard(AuditRepositoryProvider.ELASTICSEARCH,
                new ElasticsearchAuditRepository(null, "identity-hub-audit-v1"));

        assertThatCode(guard::afterPropertiesSet).doesNotThrowAnyException();
    }

    @Test
    void rejectsElasticsearchProviderWithMysqlImplementation() {
        AuditRepositoryGuard guard = guard(AuditRepositoryProvider.ELASTICSEARCH,
                new MybatisAuditRepository(null));

        assertThatThrownBy(guard::afterPropertiesSet)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("provider: ELASTICSEARCH");
    }

    @Test
    void rejectsUnimplementedSlsProviderEvenWhenMysqlImplementationPresent() {
        AuditRepositoryGuard guard = guard(AuditRepositoryProvider.SLS,
                new MybatisAuditRepository(null));

        assertThatThrownBy(guard::afterPropertiesSet)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("provider: SLS")
                .hasMessageContaining("legal values: MYSQL, ELASTICSEARCH, SLS");
    }

    private AuditRepositoryGuard guard(AuditRepositoryProvider provider, AuditRepository repository) {
        AuditProperties properties = new AuditProperties();
        properties.setRepository(provider);
        @SuppressWarnings("unchecked")
        ObjectProvider<AuditRepository> providerBean = mock(ObjectProvider.class);
        when(providerBean.getIfAvailable()).thenReturn(repository);
        return new AuditRepositoryGuard(properties, providerBean);
    }

    /**
     * 非 MySQL 模式实现的替身。
     *
     * @author kewen
     * @since 2026-12-15
     */
    private static final class ForeignRepository implements AuditRepository {

        @Override
        public void save(AuditEventPayload event) {
        }

        @Override
        public AuditPage findPage(AuditQuery query) {
            return new AuditPage(java.util.List.of(), 0, query.page(), query.size());
        }

        @Override
        public Optional<AuditEventView> findById(long eventId) {
            return Optional.empty();
        }

        @Override
        public long purgeBefore(Instant cutoff, int batchSize, int maxBatchesPerRun) {
            return 0;
        }
    }
}
