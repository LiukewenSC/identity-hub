package com.cu.identityhub.host.audit.internal.repository;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.Conflicts;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch.core.CreateRequest;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import com.cu.identityhub.host.audit.AuditActorType;
import com.cu.identityhub.host.audit.AuditCategory;
import com.cu.identityhub.host.audit.AuditEventView;
import com.cu.identityhub.host.audit.AuditOutcome;
import com.cu.identityhub.host.audit.AuditPage;
import com.cu.identityhub.host.audit.AuditQuery;
import com.cu.identityhub.host.audit.internal.model.AuditEventPayload;
import com.cu.identityhub.host.audit.internal.sanitize.AuditIdentifierDigest;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Elasticsearch 审计仓储：官方 Java Client 单索引实现，与 MySQL 实现共用同一中立契约。
 *
 * <p>文档 ID 为发布前生成的事件 ID，写入用 create 语义：重复投递的冲突按成功处理，
 * 与 MySQL 主键冲突吞没行为对齐，保证 MQ 至少一次投递下的幂等。
 * 查询把 {@link AuditQuery} 翻译为 bool 查询：结构化条件精确匹配、详情关键词用 match；
 * 排序按发生时间与事件 ID 倒序，与 MySQL 实现一致。所有受检异常统一包装为运行时异常
 * 抛出，分别交由 MQ 重试/死信与查询服务的统一失败映射处理，日志与异常均不携带载荷内容。</p>
 *
 * <p>列表搜索受 ES 近实时刷新影响（默认 1 秒级），按 ID 的详情读取走实时 GET；
 * 契约测试子类通过显式刷新钩子消除该差异，不改变生产写入的刷新策略。</p>
 *
 * @author kewen
 * @since 2026-12-16
 */
public class ElasticsearchAuditRepository implements AuditRepository {

    /** ES 客户端。 */
    private final ElasticsearchClient client;

    /** 审计索引名。 */
    private final String indexName;

    /**
     * 创建 ES 审计仓储。
     *
     * @param client    ES 客户端
     * @param indexName 审计索引名
     */
    public ElasticsearchAuditRepository(ElasticsearchClient client, String indexName) {
        this.client = client;
        this.indexName = indexName;
    }

    @Override
    public void save(AuditEventPayload event) {
        try {
            CreateRequest<ElasticsearchAuditDocument> createRequest =
                    new CreateRequest.Builder<ElasticsearchAuditDocument>()
                            .index(indexName)
                            .id(String.valueOf(event.eventId()))
                            .document(ElasticsearchAuditDocument.from(event))
                            .build();
            client.create(createRequest);
        } catch (ElasticsearchException e) {
            if (e.status() == 409) {
                // 同一事件因确认丢失或重放被再次消费：create 冲突即幂等命中，按成功处理，
                // 避免把正常重投打进死信（与 MySQL 实现吞主键冲突一致）。
                return;
            }
            throw wrap("save", e);
        } catch (org.elasticsearch.client.ResponseException e) {
            if (e.getResponse().getStatusLine().getStatusCode() == 409) {
                // 传输层先于类型化异常解析把冲突抛为 ResponseException，同样是幂等命中。
                return;
            }
            throw wrap("save", e);
        } catch (IOException e) {
            throw wrap("save", e);
        }
    }

    @Override
    public AuditPage findPage(AuditQuery query) {
        try {
            SearchResponse<ElasticsearchAuditDocument> response = client.search(request -> request
                    .index(indexName)
                    .query(toQuery(query))
                    .from((int) query.offset())
                    .size(query.size())
                    .trackTotalHits(track -> track.enabled(true))
                    .sort(sort -> sort.field(field -> field.field("occurredAt").order(SortOrder.Desc)))
                    .sort(sort -> sort.field(field -> field.field("eventId").order(SortOrder.Desc))),
                    ElasticsearchAuditDocument.class);
            List<AuditEventView> items = response.hits().hits().stream()
                    .map(hit -> toView(hit.source()))
                    .toList();
            long total = response.hits().total() == null ? 0L : response.hits().total().value();
            return new AuditPage(items, total, query.page(), query.size());
        } catch (IOException e) {
            throw wrap("findPage", e);
        }
    }

    @Override
    public Optional<AuditEventView> findById(long eventId) {
        try {
            var response = client.get(request -> request
                    .index(indexName)
                    .id(String.valueOf(eventId)), ElasticsearchAuditDocument.class);
            if (!response.found() || response.source() == null) {
                return Optional.empty();
            }
            return Optional.of(toView(response.source()));
        } catch (IOException e) {
            throw wrap("findById", e);
        }
    }

    @Override
    public long purgeBefore(Instant cutoff, int batchSize, int maxBatches) {
        if (cutoff == null) {
            throw new IllegalArgumentException("cutoff is required");
        }
        if (batchSize < 1 || maxBatches < 1) {
            throw new IllegalArgumentException("batchSize and maxBatchesPerRun must be positive");
        }
        long deletedTotal = 0L;
        try {
            for (int batch = 0; batch < maxBatches; batch++) {
                var response = client.deleteByQuery(request -> request
                        .index(indexName)
                        .query(query -> query.range(range -> range
                                .longNumber(longRange -> longRange
                                        .field("occurredAt")
                                        .lt(cutoff.toEpochMilli()))))
                        .maxDocs((long) batchSize)
                        .conflicts(Conflicts.Proceed)
                        .refresh(true));
                // 部分分片失败/超时不能当作正常完成：抛出让清理任务记录失败并次日重扫，
                // 消息只带失败计数与超时标记，不携带分片失败详情（可能含索引/节点信息）。
                if (response.failures() != null && !response.failures().isEmpty()
                        || Boolean.TRUE.equals(response.timedOut())) {
                    throw new IllegalStateException(
                            "Elasticsearch audit operation failed: purgeBefore"
                                    + " failures=" + (response.failures() == null
                                            ? 0 : response.failures().size())
                                    + " timedOut=" + response.timedOut()
                                    + " deleted=" + response.deleted());
                }
                long deleted = response.deleted() == null ? 0L : response.deleted();
                deletedTotal += deleted;
                if (deleted < batchSize) {
                    break;
                }
            }
        } catch (IOException e) {
            throw wrap("purgeBefore", e);
        }
        return deletedTotal;
    }

    /**
     * 把中立查询翻译为 bool 查询。结构化条件全部精确匹配（terms/term/range），
     * 详情关键词单独用 match 作用于 detailJson 字段，与 MySQL 的 ngram 短语匹配
     * 只在“包含关键词”层面近似对齐。
     *
     * @param query 查询条件
     * @return ES 查询
     */
    private Query toQuery(AuditQuery query) {
        List<Query> clauses = new ArrayList<>();
        if (query.occurredFrom() != null) {
            clauses.add(Query.of(q -> q.range(range -> range
                    .longNumber(longRange -> longRange
                            .field("occurredAt")
                            .gte(query.occurredFrom().toEpochMilli())))));
        }
        if (query.occurredTo() != null) {
            clauses.add(Query.of(q -> q.range(range -> range
                    .longNumber(longRange -> longRange
                            .field("occurredAt")
                            .lt(query.occurredTo().toEpochMilli())))));
        }
        if (!query.categories().isEmpty()) {
            clauses.add(termsQuery("category",
                    query.categories().stream().map(Enum::name).toList()));
        }
        if (!query.actions().isEmpty()) {
            clauses.add(termsQuery("action", new ArrayList<>(query.actions())));
        }
        if (!query.outcomes().isEmpty()) {
            clauses.add(termsQuery("outcome",
                    query.outcomes().stream().map(Enum::name).toList()));
        }
        addTerm(clauses, "actorType", query.actorType() == null ? null : query.actorType().name());
        addTerm(clauses, "actorId", query.actorId());
        addTerm(clauses, "targetType", query.targetType());
        addTerm(clauses, "targetId", query.targetId());
        addTerm(clauses, "applicationInstanceId", query.applicationInstanceId());
        addTerm(clauses, "authnSourceInstanceId", query.authnSourceInstanceId());
        addTerm(clauses, "loginStateId", query.loginStateId());
        addTerm(clauses, "traceId", query.traceId());
        addTerm(clauses, "ip", query.ip());
        addTerm(clauses, "resultCode", query.resultCode());
        if (hasText(query.detailKeyword())) {
            clauses.add(Query.of(q -> q.match(match -> match
                    .field("detailJson")
                    .query(query.detailKeyword()))));
        }
        return Query.of(q -> q.bool(bool -> bool.must(clauses)));
    }

    /**
     * 构造 terms 精确匹配子句。
     *
     * @param field  字段名
     * @param values 取值集合
     * @return terms 查询
     */
    private Query termsQuery(String field, List<String> values) {
        return Query.of(q -> q.terms(terms -> terms
                .field(field)
                .terms(termList -> termList.value(
                        values.stream().map(FieldValue::of).toList()))));
    }

    /**
     * 非空白时追加 term 精确匹配子句。
     *
     * @param clauses 子句收集器
     * @param field   字段名
     * @param value   取值
     */
    private void addTerm(List<Query> clauses, String field, String value) {
        if (hasText(value)) {
            clauses.add(Query.of(q -> q.term(term -> term
                    .field(field)
                    .value(FieldValue.of(value)))));
        }
    }

    private AuditEventView toView(ElasticsearchAuditDocument doc) {
        // source 为空只可能出现在索引映射与数据不一致时，此时整页查询应明确失败，
        // 与 MySQL 实现对未知枚举值抛错的行为一致，不静默跳行掩盖数据问题。
        if (doc == null) {
            throw new IllegalStateException("Elasticsearch audit hit has no source");
        }
        return new AuditEventView(
                doc.getEventId(),
                Instant.ofEpochMilli(doc.getOccurredAt()),
                AuditCategory.valueOf(doc.getCategory()),
                doc.getAction(),
                AuditOutcome.valueOf(doc.getOutcome()),
                AuditActorType.valueOf(doc.getActorType()),
                doc.getActorId(),
                doc.getActorName(),
                doc.getTargetType(),
                doc.getTargetId(),
                doc.getTargetName(),
                doc.getApplicationInstanceId(),
                doc.getAuthnSourceInstanceId(),
                // 视图只给掩码摘要（前 8 位 + … + 后 4 位，短值全掩码），与 MySQL 实现同口径。
                AuditIdentifierDigest.mask(doc.getLoginStateId()),
                AuditIdentifierDigest.mask(doc.getTraceId()),
                doc.getIp(),
                doc.getUserAgent(),
                doc.getRequestPath(),
                doc.getResultCode(),
                doc.getDetailJson() == null ? "{}" : doc.getDetailJson());
    }

    /**
     * 包装 ES 受检异常为运行时异常。消息只包含失败阶段，不携带载荷、索引文档或凭据，
     * 保证日志与上层错误响应中不出现审计敏感内容。
     *
     * @param operation 失败阶段
     * @param cause     原始异常
     * @return 可抛出的运行时异常
     */
    private IllegalStateException wrap(String operation, Exception cause) {
        return new IllegalStateException("Elasticsearch audit operation failed: " + operation, cause);
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
