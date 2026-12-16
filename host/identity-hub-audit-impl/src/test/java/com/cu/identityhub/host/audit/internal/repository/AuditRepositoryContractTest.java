package com.cu.identityhub.host.audit.internal.repository;

import com.cu.identityhub.host.audit.AuditActorType;
import com.cu.identityhub.host.audit.AuditCategory;
import com.cu.identityhub.host.audit.AuditEventView;
import com.cu.identityhub.host.audit.AuditOutcome;
import com.cu.identityhub.host.audit.AuditPage;
import com.cu.identityhub.host.audit.AuditQuery;
import com.cu.identityhub.host.audit.internal.model.AuditEventPayload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 审计仓储共享契约：MySQL 实现运行本套用例，ES 变更时复用同一组断言。
 *
 * @author kewen
 * @since 2026-12-14
 */
abstract class AuditRepositoryContractTest {

    /** 当前测试使用的仓储实现。 */
    protected abstract AuditRepository repository();

    /** 清空当前实现的测试数据。 */
    protected abstract void reset();

    @BeforeEach
    void cleanRepository() {
        reset();
    }

    @Test
    void saveIsIdempotentByEventId() {
        AuditEventPayload event = payload(1001L, 1_000L, AuditCategory.ADMIN_OP,
                AuditOutcome.SUCCESS, "7", "42");

        repository().save(event);
        repository().save(event);

        assertThat(repository().findById(1001L)).isPresent();
        AuditPage page = repository().findPage(AuditQuery.builder().page(1, 20).build());
        assertThat(page.total()).isEqualTo(1);
        assertThat(page.items()).hasSize(1);
    }

    @Test
    void filtersByCategoryActorTargetAndTime() {
        repository().save(payload(2001L, 1_000L, AuditCategory.ADMIN_OP,
                AuditOutcome.SUCCESS, "7", "42"));
        repository().save(payload(2002L, 2_000L, AuditCategory.AUTHN,
                AuditOutcome.FAILURE, "7", "43"));
        repository().save(payload(2003L, 3_000L, AuditCategory.ADMIN_OP,
                AuditOutcome.FAILURE, "8", "42"));

        assertThat(repository().findPage(AuditQuery.builder()
                .categories(java.util.Set.of(AuditCategory.ADMIN_OP)).page(1, 20).build()).total())
                .isEqualTo(2);
        assertThat(repository().findPage(AuditQuery.builder()
                .actorId("7").page(1, 20).build()).total())
                .isEqualTo(2);
        assertThat(repository().findPage(AuditQuery.builder()
                .target("USER", "42").page(1, 20).build()).total())
                .isEqualTo(2);
        assertThat(repository().findPage(AuditQuery.builder()
                .outcomes(java.util.Set.of(AuditOutcome.FAILURE)).page(1, 20).build()).total())
                .isEqualTo(2);
        assertThat(repository().findPage(AuditQuery.builder()
                .occurredBetween(Instant.ofEpochMilli(2_000L), null).page(1, 20).build()).total())
                .isEqualTo(2);
        assertThat(repository().findPage(AuditQuery.builder()
                .resultCode("OK").page(1, 20).build()).total())
                .isEqualTo(3);
    }

    @Test
    void paginatesAndSortsByOccurredAtThenId() {
        repository().save(payload(3001L, 1_000L, AuditCategory.AUTHN,
                AuditOutcome.SUCCESS, "7", "42"));
        repository().save(payload(3002L, 2_000L, AuditCategory.AUTHN,
                AuditOutcome.SUCCESS, "7", "42"));
        repository().save(payload(3003L, 3_000L, AuditCategory.AUTHN,
                AuditOutcome.SUCCESS, "7", "42"));

        AuditPage first = repository().findPage(AuditQuery.builder().page(1, 2).build());
        AuditPage second = repository().findPage(AuditQuery.builder().page(2, 2).build());

        assertThat(first.total()).isEqualTo(3);
        assertThat(first.items()).extracting(AuditEventView::eventId)
                .containsExactly(3003L, 3002L);
        assertThat(second.items()).extracting(AuditEventView::eventId)
                .containsExactly(3001L);
    }

    @Test
    void purgesOnlyEventsBeforeCutoff() {
        long now = Instant.now().toEpochMilli();
        long old = Instant.now().minus(200, ChronoUnit.DAYS).toEpochMilli();
        repository().save(payload(4001L, old, AuditCategory.AUTHN,
                AuditOutcome.SUCCESS, "7", "42"));
        repository().save(payload(4002L, now, AuditCategory.AUTHN,
                AuditOutcome.SUCCESS, "7", "42"));

        long deleted = repository().purgeBefore(Instant.now().minus(180, ChronoUnit.DAYS), 1000, 100);

        assertThat(deleted).isEqualTo(1);
        assertThat(repository().findById(4001L)).isEmpty();
        assertThat(repository().findById(4002L)).isPresent();
    }

    @Test
    void masksStoredIdentifiersInViews() {
        String storedLoginStateId = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        String storedTraceId = "fedcba9876543210fedcba9876543210fedcba9876543210fedcba9876543210";
        AuditEventPayload event = new AuditEventPayload(5001L, 5_000L, AuditCategory.AUTHN,
                "test.action", AuditOutcome.SUCCESS, AuditActorType.ADMIN, "7", "actor",
                "USER", "42", "target", "app-1", "authn-1", storedLoginStateId, storedTraceId,
                "10.0.0.1", "JUnit", "/api/test", "OK", "{}");

        repository().save(event);

        AuditEventView byId = repository().findById(5001L).orElseThrow();
        assertThat(byId.loginStateId()).isEqualTo("01234567…cdef");
        assertThat(byId.traceId()).isEqualTo("fedcba98…3210");
        assertThat(byId.loginStateId()).isNotEqualTo(storedLoginStateId);
        assertThat(repository().findPage(AuditQuery.builder().page(1, 20).build())
                .items().get(0).loginStateId()).isEqualTo("01234567…cdef");
    }

    @Test
    void fullyMasksShortStoredIdentifiersInViews() {
        repository().save(payload(5002L, 5_000L, AuditCategory.AUTHN,
                AuditOutcome.SUCCESS, "7", "42"));

        AuditEventView view = repository().findById(5002L).orElseThrow();

        // payload 夹具中的 login-1/trace-1 不足 13 字符，视图一律全掩码不保留片段。
        assertThat(view.loginStateId()).isEqualTo("***");
        assertThat(view.traceId()).isEqualTo("***");
    }

    @Test
    void missingEventReturnsEmpty() {
        assertThat(repository().findById(999_999L)).isEmpty();
    }

    /**
     * 构造测试事件。
     *
     * @param eventId  事件 ID
     * @param occurred 发生时间
     * @param category 类别
     * @param outcome  结果
     * @param actorId  操作者标识
     * @param targetId 目标标识
     * @return 审计事件载荷
     */
    protected AuditEventPayload payload(long eventId, long occurred, AuditCategory category,
                                        AuditOutcome outcome, String actorId, String targetId) {
        return new AuditEventPayload(eventId, occurred, category, "test.action", outcome,
                AuditActorType.ADMIN, actorId, "actor", "USER", targetId, "target",
                "app-1", "authn-1", "login-1", "trace-1", "10.0.0.1", "JUnit",
                "/api/test", "OK", "{}");
    }
}
