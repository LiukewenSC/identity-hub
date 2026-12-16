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

    /**
     * 写入钩子：默认实现直接落库；近实时存储（如 ES）的子类覆写为显式刷新，
     * 保证“刚保存即可搜索”的契约断言不依赖存储刷新间隔。
     *
     * @param event 审计事件载荷
     */
    protected void save(AuditEventPayload event) {
        repository().save(event);
        afterSave();
    }

    /** 写入后的可见性处理钩子；同步可见的存储无需处理。 */
    protected void afterSave() {
    }

    @BeforeEach
    void cleanRepository() {
        reset();
    }

    @Test
    void saveIsIdempotentByEventId() {
        AuditEventPayload event = payload(1001L, 1_000L, AuditCategory.ADMIN_OP,
                AuditOutcome.SUCCESS, "7", "42");

        save(event);
        save(event);

        assertThat(repository().findById(1001L)).isPresent();
        AuditPage page = repository().findPage(AuditQuery.builder().page(1, 20).build());
        assertThat(page.total()).isEqualTo(1);
        assertThat(page.items()).hasSize(1);
    }

    @Test
    void filtersByCategoryActorTargetAndTime() {
        save(payload(2001L, 1_000L, AuditCategory.ADMIN_OP,
                AuditOutcome.SUCCESS, "7", "42"));
        save(payload(2002L, 2_000L, AuditCategory.AUTHN,
                AuditOutcome.FAILURE, "7", "43"));
        save(payload(2003L, 3_000L, AuditCategory.ADMIN_OP,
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
        save(payload(3001L, 1_000L, AuditCategory.AUTHN,
                AuditOutcome.SUCCESS, "7", "42"));
        save(payload(3002L, 2_000L, AuditCategory.AUTHN,
                AuditOutcome.SUCCESS, "7", "42"));
        save(payload(3003L, 3_000L, AuditCategory.AUTHN,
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
        save(payload(4001L, old, AuditCategory.AUTHN,
                AuditOutcome.SUCCESS, "7", "42"));
        save(payload(4002L, now, AuditCategory.AUTHN,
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

        save(event);

        AuditEventView byId = repository().findById(5001L).orElseThrow();
        assertThat(byId.loginStateId()).isEqualTo("01234567…cdef");
        assertThat(byId.traceId()).isEqualTo("fedcba98…3210");
        assertThat(byId.loginStateId()).isNotEqualTo(storedLoginStateId);
        assertThat(repository().findPage(AuditQuery.builder().page(1, 20).build())
                .items().get(0).loginStateId()).isEqualTo("01234567…cdef");
    }

    @Test
    void fullyMasksShortStoredIdentifiersInViews() {
        save(payload(5002L, 5_000L, AuditCategory.AUTHN,
                AuditOutcome.SUCCESS, "7", "42"));

        AuditEventView view = repository().findById(5002L).orElseThrow();

        // payload 夹具中的 login-1/trace-1 不足 13 字符，视图一律全掩码不保留片段。
        assertThat(view.loginStateId()).isEqualTo("***");
        assertThat(view.traceId()).isEqualTo("***");
    }

    @Test
    void filtersByDetailKeyword() {
        save(payloadWithDetail(5001L, 1_000L, AuditCategory.ADMIN_OP, AuditOutcome.SUCCESS,
                "7", "42", "{\"reason\":\"password expired for account\"}"));
        save(payloadWithDetail(5002L, 2_000L, AuditCategory.AUTHN, AuditOutcome.FAILURE,
                "8", "43", "{\"reason\":\"密码已经过期，请修改密码\"}"));
        save(payloadWithDetail(5003L, 3_000L, AuditCategory.ADMIN_OP, AuditOutcome.FAILURE,
                "7", "44", "{\"reason\":\"network timeout while connecting\"}"));

        AuditPage english = repository().findPage(AuditQuery.builder()
                .detailKeyword("expired").page(1, 20).build());
        assertThat(english.total()).isEqualTo(1);
        assertThat(english.items()).extracting(AuditEventView::eventId).containsExactly(5001L);

        AuditPage chinese = repository().findPage(AuditQuery.builder()
                .detailKeyword("密码已经").page(1, 20).build());
        assertThat(chinese.total()).isEqualTo(1);
        assertThat(chinese.items()).extracting(AuditEventView::eventId).containsExactly(5002L);

        assertThat(repository().findPage(AuditQuery.builder()
                .categories(java.util.Set.of(AuditCategory.AUTHN))
                .detailKeyword("expired").page(1, 20).build()).total())
                .isEqualTo(0);
        assertThat(repository().findPage(AuditQuery.builder()
                .detailKeyword("nonexistenttoken").page(1, 20).build()).total())
                .isEqualTo(0);
        // 含引号片段：详情 JSON 的键名带引号，转义错误会破坏两模式的查询语法
        assertThat(repository().findPage(AuditQuery.builder()
                .detailKeyword("\"reason\"").page(1, 20).build()).total())
                .isEqualTo(3);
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
        return payloadWithDetail(eventId, occurred, category, outcome, actorId, targetId, "{}");
    }

    /**
     * 构造指定详情的测试事件。
     *
     * @param eventId    事件 ID
     * @param occurred   发生时间，epoch 毫秒
     * @param category   类别
     * @param outcome    结果
     * @param actorId    操作者标识
     * @param targetId   目标标识
     * @param detailJson 详情 JSON
     * @return 审计事件载荷
     */
    protected AuditEventPayload payloadWithDetail(long eventId, long occurred, AuditCategory category,
                                                  AuditOutcome outcome, String actorId, String targetId,
                                                  String detailJson) {
        return new AuditEventPayload(eventId, occurred, category, "test.action", outcome,
                AuditActorType.ADMIN, actorId, "actor", "USER", targetId, "target",
                "app-1", "authn-1", "login-1", "trace-1", "10.0.0.1", "JUnit",
                "/api/test", "OK", detailJson);
    }
}
