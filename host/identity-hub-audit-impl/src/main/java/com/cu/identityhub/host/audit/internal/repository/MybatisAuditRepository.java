package com.cu.identityhub.host.audit.internal.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cu.identityhub.host.audit.AuditActorType;
import com.cu.identityhub.host.audit.AuditCategory;
import com.cu.identityhub.host.audit.AuditEventView;
import com.cu.identityhub.host.audit.AuditOutcome;
import com.cu.identityhub.host.audit.AuditPage;
import com.cu.identityhub.host.audit.AuditQuery;
import com.cu.identityhub.host.audit.internal.entity.AuditEventEntity;
import com.cu.identityhub.host.audit.internal.model.AuditEventPayload;
import com.cu.identityhub.host.audit.internal.repository.mapper.AuditEventMapper;
import com.cu.identityhub.host.audit.internal.sanitize.AuditIdentifierDigest;
import org.springframework.dao.DuplicateKeyException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * MySQL 审计仓储：MyBatis-Plus 负责单行写入、按主键读取、条件计数、受限列表与批量留存清理。
 *
 * <p>查询使用 LambdaQueryWrapper，不拼接用户输入；分页只追加经校验的整数限制。
 * 详情 JSON 原样存取；除结构化过滤外可选按详情关键词走 ngram FULLTEXT 匹配。
 * 事件 ID 是主键，重复写入按成功处理，保证 MQ 至少一次投递下的幂等。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
public class MybatisAuditRepository implements AuditRepository {

    /** 审计事件 Mapper。 */
    private final AuditEventMapper mapper;

    /**
     * 创建 MySQL 审计仓储。
     *
     * @param mapper 审计事件 Mapper
     */
    public MybatisAuditRepository(AuditEventMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public void save(AuditEventPayload event) {
        try {
            mapper.insert(toEntity(event));
        } catch (DuplicateKeyException e) {
            // 同一事件因确认丢失或重放被再次消费：按成功处理，避免把幂等重投打进死信。
        }
    }

    @Override
    public AuditPage findPage(AuditQuery query) {
        LambdaQueryWrapper<AuditEventEntity> wrapper = Wrappers.lambdaQuery();
        if (query.occurredFrom() != null) {
            wrapper.ge(AuditEventEntity::getOccurredAt, query.occurredFrom().toEpochMilli());
        }
        if (query.occurredTo() != null) {
            wrapper.lt(AuditEventEntity::getOccurredAt, query.occurredTo().toEpochMilli());
        }
        wrapper.in(!query.categories().isEmpty(), AuditEventEntity::getCategory,
                names(query.categories()));
        wrapper.in(!query.actions().isEmpty(), AuditEventEntity::getAction, query.actions());
        wrapper.in(!query.outcomes().isEmpty(), AuditEventEntity::getOutcome,
                names(query.outcomes()));
        wrapper.eq(query.actorType() != null, AuditEventEntity::getActorType,
                query.actorType() == null ? null : query.actorType().name());
        wrapper.eq(hasText(query.actorId()), AuditEventEntity::getActorId, query.actorId());
        wrapper.eq(hasText(query.targetType()), AuditEventEntity::getTargetType, query.targetType());
        wrapper.eq(hasText(query.targetId()), AuditEventEntity::getTargetId, query.targetId());
        wrapper.eq(hasText(query.applicationInstanceId()), AuditEventEntity::getApplicationInstanceId,
                query.applicationInstanceId());
        wrapper.eq(hasText(query.authnSourceInstanceId()), AuditEventEntity::getAuthnSourceInstanceId,
                query.authnSourceInstanceId());
        wrapper.eq(hasText(query.loginStateId()), AuditEventEntity::getLoginStateId,
                query.loginStateId());
        wrapper.eq(hasText(query.traceId()), AuditEventEntity::getTraceId, query.traceId());
        wrapper.eq(hasText(query.ip()), AuditEventEntity::getIp, query.ip());
        wrapper.eq(hasText(query.resultCode()), AuditEventEntity::getResultCode, query.resultCode());
        if (hasText(query.detailKeyword())) {
            // 详情关键词走 ngram FULLTEXT 匹配：关键词经参数绑定传入，不拼接用户输入。
            // 选用 BOOLEAN 模式短语：ngram 的 NATURAL 模式按 bigram 的 OR 命中求相关性，
            // 任意文档的 JSON 键名都可能命中查询片段而误报；短语要求片段连续出现，
            // 即“详情包含该子串”语义，与 ES 的 match 只在该层面近似对齐，差异由契约测试锁定。
            // 关键词内部的引号/反斜杠先转义再包短语引号，防止破坏短语语法（参数绑定防 SQL 注入）。
            String phrase = "\"" + query.detailKeyword()
                    .replace("\\", "\\\\")
                    .replace("\"", "\\\"") + "\"";
            wrapper.apply("MATCH(detail_json) AGAINST({0} IN BOOLEAN MODE)", phrase);
        }
        wrapper.orderByDesc(AuditEventEntity::getOccurredAt, AuditEventEntity::getId);

        // 分页参数已由查询服务限制为有限的正整数；MP 分页插件未在项目中装配，
        // 因此计数与受限列表都经同一条件构造器生成，LIMIT/OFFSET 只拼接校验后的整数。
        long total = mapper.selectCount(wrapper);
        List<AuditEventEntity> entities = mapper.selectList(
                wrapper.last("LIMIT " + query.size() + " OFFSET " + query.offset()));
        List<AuditEventView> items = entities.stream().map(this::toView).toList();
        return new AuditPage(items, total, query.page(), query.size());
    }

    @Override
    public Optional<AuditEventView> findById(long eventId) {
        return Optional.ofNullable(mapper.selectById(eventId)).map(this::toView);
    }

    @Override
    public long purgeBefore(Instant cutoff, int batchSize, int maxBatches) {
        if (cutoff == null) {
            throw new IllegalArgumentException("cutoff is required");
        }
        if (batchSize < 1 || maxBatches < 1) {
            throw new IllegalArgumentException("batchSize and maxBatchesPerRun must be positive");
        }
        long deletedTotal = 0;
        for (int batch = 0; batch < maxBatches; batch++) {
            LambdaQueryWrapper<AuditEventEntity> wrapper = Wrappers.lambdaQuery();
            wrapper.lt(AuditEventEntity::getOccurredAt, cutoff.toEpochMilli())
                    .orderByAsc(AuditEventEntity::getOccurredAt)
                    .last("LIMIT " + batchSize);
            int deleted = mapper.delete(wrapper);
            deletedTotal += deleted;
            if (deleted < batchSize) {
                break;
            }
        }
        return deletedTotal;
    }

    private AuditEventEntity toEntity(AuditEventPayload event) {
        AuditEventEntity entity = new AuditEventEntity();
        entity.setId(event.eventId());
        entity.setOccurredAt(event.occurredAt());
        entity.setCategory(event.category().name());
        entity.setAction(event.action());
        entity.setOutcome(event.outcome().name());
        entity.setActorType(event.actorType().name());
        entity.setActorId(event.actorId());
        entity.setActorName(event.actorName());
        entity.setTargetType(event.targetType());
        entity.setTargetId(event.targetId());
        entity.setTargetName(event.targetName());
        entity.setApplicationInstanceId(event.applicationInstanceId());
        entity.setAuthnSourceInstanceId(event.authnSourceInstanceId());
        entity.setLoginStateId(event.loginStateId());
        entity.setTraceId(event.traceId());
        entity.setIp(event.ip());
        entity.setUserAgent(event.userAgent());
        entity.setRequestPath(event.requestPath());
        entity.setResultCode(event.resultCode());
        entity.setDetailJson(event.detailJson());
        entity.setCreateTime(event.occurredAt());
        entity.setUpdateTime(event.occurredAt());
        return entity;
    }

    private AuditEventView toView(AuditEventEntity entity) {
        return new AuditEventView(
                entity.getId(),
                Instant.ofEpochMilli(entity.getOccurredAt()),
                AuditCategory.valueOf(entity.getCategory()),
                entity.getAction(),
                AuditOutcome.valueOf(entity.getOutcome()),
                AuditActorType.valueOf(entity.getActorType()),
                entity.getActorId(),
                entity.getActorName(),
                entity.getTargetType(),
                entity.getTargetId(),
                entity.getTargetName(),
                entity.getApplicationInstanceId(),
                entity.getAuthnSourceInstanceId(),
                // 视图只给掩码摘要：前 8 位 + … + 后 4 位（短值全掩码），完整摘要与原文均不经接口返回。
                AuditIdentifierDigest.mask(entity.getLoginStateId()),
                AuditIdentifierDigest.mask(entity.getTraceId()),
                entity.getIp(),
                entity.getUserAgent(),
                entity.getRequestPath(),
                entity.getResultCode(),
                entity.getDetailJson());
    }

    private List<String> names(java.util.Collection<? extends Enum<?>> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        for (Enum<?> value : values) {
            if (value != null) {
                names.add(value.name());
            }
        }
        return names;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
