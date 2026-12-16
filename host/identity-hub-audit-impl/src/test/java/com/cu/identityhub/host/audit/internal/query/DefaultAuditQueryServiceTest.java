package com.cu.identityhub.host.audit.internal.query;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.audit.AuditEventView;
import com.cu.identityhub.host.audit.AuditPage;
import com.cu.identityhub.host.audit.AuditQuery;
import com.cu.identityhub.host.audit.internal.model.AuditEventPayload;
import com.cu.identityhub.host.audit.internal.repository.AuditRepository;
import com.cu.identityhub.host.audit.internal.sanitize.AuditIdentifierDigest;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证审计查询的分页边界、深分页拒绝与存储故障映射。
 *
 * @author kewen
 * @since 2026-12-14
 */
class DefaultAuditQueryServiceTest {

    @Test
    void rejectsInvalidPageSizeAndDeepPagination() {
        DefaultAuditQueryService service = new DefaultAuditQueryService(new NoopRepository());

        assertThatThrownBy(() -> service.findPage(AuditQuery.builder().page(0, 20).build()))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("INVALID_PAGE");
        assertThatThrownBy(() -> service.findPage(AuditQuery.builder().page(1, 0).build()))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("INVALID_PAGE_SIZE");
        assertThatThrownBy(() -> service.findPage(AuditQuery.builder().page(1, 101).build()))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("INVALID_PAGE_SIZE");
        assertThatThrownBy(() -> service.findPage(AuditQuery.builder().page(101, 100).build()))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("DEEP_PAGINATION_NOT_SUPPORTED");
    }

    @Test
    void rejectsTooShortOrTooLongDetailKeyword() {
        DefaultAuditQueryService service = new DefaultAuditQueryService(new NoopRepository());

        assertThatThrownBy(() -> service.findPage(AuditQuery.builder()
                .detailKeyword("a").page(1, 20).build()))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("INVALID_DETAIL_KEYWORD");
        assertThatThrownBy(() -> service.findPage(AuditQuery.builder()
                .detailKeyword("密".repeat(129)).page(1, 20).build()))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("INVALID_DETAIL_KEYWORD");
    }

    @Test
    void normalizesBlankDetailKeywordAndPassesValidKeyword() {
        DefaultAuditQueryService service = new DefaultAuditQueryService(new NoopRepository());

        AuditQuery blank = AuditQuery.builder().detailKeyword("   ").page(1, 20).build();
        assertThat(blank.detailKeyword()).isNull();
        assertThat(service.findPage(blank).total()).isZero();

        AuditQuery valid = AuditQuery.builder().detailKeyword("  密码过期  ").page(1, 20).build();
        assertThat(valid.detailKeyword()).isEqualTo("密码过期");
        assertThat(service.findPage(valid).total()).isZero();
    }

    @Test
    void mapsRepositoryFailureToQueryFailed() {
        AuditRepository failing = new NoopRepository() {
            @Override
            public AuditPage findPage(AuditQuery query) {
                throw new IllegalStateException("db down");
            }
        };
        DefaultAuditQueryService service = new DefaultAuditQueryService(failing);

        assertThatThrownBy(() -> service.findPage(AuditQuery.builder().page(1, 20).build()))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("AUDIT_QUERY_FAILED");
    }

    @Test
    void hashesIdentifierFiltersBeforeDelegatingToRepository() {
        AtomicReference<AuditQuery> captured = new AtomicReference<>();
        DefaultAuditQueryService service = new DefaultAuditQueryService(new NoopRepository() {
            @Override
            public AuditPage findPage(AuditQuery query) {
                captured.set(query);
                return new AuditPage(List.of(), 0, query.page(), query.size());
            }
        });

        service.findPage(AuditQuery.builder()
                .actorId("42")
                .loginStateId("LS_raw-login-state-1234567890")
                .traceId("TR_raw-trace-1234567890")
                .page(1, 20)
                .build());

        assertThat(captured.get().loginStateId())
                .isEqualTo(AuditIdentifierDigest.digest("LS_raw-login-state-1234567890"))
                .isNotEqualTo("LS_raw-login-state-1234567890");
        assertThat(captured.get().traceId())
                .isEqualTo(AuditIdentifierDigest.digest("TR_raw-trace-1234567890"))
                .isNotEqualTo("TR_raw-trace-1234567890");
        assertThat(captured.get().actorId()).isEqualTo("42");
    }

    @Test
    void blankIdentifierFilterStaysBlankSoRepositoryDoesNotFilter() {
        AtomicReference<AuditQuery> captured = new AtomicReference<>();
        DefaultAuditQueryService service = new DefaultAuditQueryService(new NoopRepository() {
            @Override
            public AuditPage findPage(AuditQuery query) {
                captured.set(query);
                return new AuditPage(List.of(), 0, query.page(), query.size());
            }
        });

        service.findPage(AuditQuery.builder().loginStateId("   ").page(1, 20).build());

        assertThat(captured.get().loginStateId()).isEmpty();
        assertThat(captured.get().traceId()).isNull();
    }

    @Test
    void masksIdentifiersInPageAndDetailViews() {
        String storedLoginStateId = AuditIdentifierDigest.digest("LS_raw-login-state-1234567890");
        String storedTraceId = AuditIdentifierDigest.digest("TR_raw-trace-1234567890");
        AuditEventView view = new AuditEventView(1L, Instant.now(), null, "a", null, null,
                "42", null, null, null, null, null, null, storedLoginStateId, storedTraceId,
                null, null, null, null, "{}");
        DefaultAuditQueryService service = new DefaultAuditQueryService(new NoopRepository() {
            @Override
            public AuditPage findPage(AuditQuery query) {
                return new AuditPage(List.of(view), 1, query.page(), query.size());
            }

            @Override
            public Optional<AuditEventView> findById(long eventId) {
                return Optional.of(view);
            }
        });

        AuditEventView pageView = service.findPage(AuditQuery.builder().page(1, 20).build())
                .items().get(0);
        AuditEventView detailView = service.findById(1L).orElseThrow();

        assertThat(pageView.loginStateId())
                .isEqualTo(AuditIdentifierDigest.mask(storedLoginStateId))
                .isNotEqualTo(storedLoginStateId)
                .doesNotContain("LS_raw-login-state-1234567890");
        assertThat(detailView.traceId())
                .isEqualTo(AuditIdentifierDigest.mask(storedTraceId))
                .isNotEqualTo(storedTraceId);
        assertThat(pageView.actorId()).isEqualTo("42");
    }

    @Test
    void returnsDetailFromRepository() {
        Instant now = Instant.now();
        AuditEventView view = new AuditEventView(1L, now, null, "a", null, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null, "{}");
        DefaultAuditQueryService service = new DefaultAuditQueryService(new NoopRepository() {
            @Override
            public Optional<AuditEventView> findById(long eventId) {
                return Optional.of(view);
            }
        });

        assertThat(service.findById(1L)).contains(view);
    }

    /**
     * 空存储替身：默认返回空页。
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
