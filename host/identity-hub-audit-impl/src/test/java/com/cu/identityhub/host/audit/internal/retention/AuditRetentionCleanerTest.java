package com.cu.identityhub.host.audit.internal.retention;

import com.cu.identityhub.host.audit.AuditEventView;
import com.cu.identityhub.host.audit.AuditPage;
import com.cu.identityhub.host.audit.AuditQuery;
import com.cu.identityhub.host.audit.internal.config.AuditProperties;
import com.cu.identityhub.host.audit.internal.config.AuditRepositoryProvider;
import com.cu.identityhub.host.audit.internal.model.AuditEventPayload;
import com.cu.identityhub.host.audit.internal.repository.AuditRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * 验证留存清理按配置天数计算截止时间，且存储故障不向外抛出。
 *
 * @author kewen
 * @since 2026-12-14
 */
class AuditRetentionCleanerTest {

    @Test
    void purgesWithConfiguredRetentionWindow() {
        AtomicReference<Instant> cutoff = new AtomicReference<>();
        int[] batch = new int[2];
        AuditProperties properties = properties();
        AuditRetentionCleaner cleaner = new AuditRetentionCleaner(new NoopRepository() {
            @Override
            public long purgeBefore(Instant value, int batchSize, int maxBatchesPerRun) {
                cutoff.set(value);
                batch[0] = batchSize;
                batch[1] = maxBatchesPerRun;
                return 5;
            }
        }, properties);

        cleaner.purgeExpired();

        assertThat(cutoff.get()).isBetween(
                Instant.now().minus(181, ChronoUnit.DAYS),
                Instant.now().minus(179, ChronoUnit.DAYS));
        assertThat(batch).containsExactly(
                properties.getRetention().getBatchSize(),
                properties.getRetention().getMaxBatchesPerRun());
    }

    @Test
    void swallowsRepositoryFailure() {
        AuditRetentionCleaner cleaner = new AuditRetentionCleaner(new NoopRepository() {
            @Override
            public long purgeBefore(Instant cutoff, int batchSize, int maxBatchesPerRun) {
                throw new IllegalStateException("db down");
            }
        }, properties());

        assertThatCode(cleaner::purgeExpired).doesNotThrowAnyException();
    }

    private AuditProperties properties() {
        AuditProperties properties = new AuditProperties();
        properties.setRepository(AuditRepositoryProvider.MYSQL);
        properties.getRetention().setDays(180);
        return properties;
    }

    /**
     * 空存储替身。
     *
     * @author kewen
     * @since 2026-12-14
     */
    private static class NoopRepository implements AuditRepository {

        @Override
        public void save(AuditEventPayload event) {
        }

        @Override
        public AuditPage findPage(AuditQuery query) {
            return new AuditPage(List.of(), 0, query.page(), query.size());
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
