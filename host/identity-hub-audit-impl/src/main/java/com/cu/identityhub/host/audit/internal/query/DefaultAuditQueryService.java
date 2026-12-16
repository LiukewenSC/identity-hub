package com.cu.identityhub.host.audit.internal.query;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.host.audit.AuditErrors;
import com.cu.identityhub.host.audit.AuditEventView;
import com.cu.identityhub.host.audit.AuditPage;
import com.cu.identityhub.host.audit.AuditQuery;
import com.cu.identityhub.host.audit.AuditQueryService;
import com.cu.identityhub.host.audit.internal.repository.AuditRepository;
import com.cu.identityhub.host.audit.internal.sanitize.AuditIdentifierDigest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 审计查询服务实现：校验分页边界并委托当前仓储实现，查询失败不改变任何业务状态。
 *
 * @author kewen
 * @since 2026-12-14
 */
public class DefaultAuditQueryService implements AuditQueryService {

    /** 诊断日志；只记录异常类。 */
    private static final Logger log = LoggerFactory.getLogger(DefaultAuditQueryService.class);

    /** 每页最大条数。 */
    private static final int MAX_PAGE_SIZE = 100;

    /** 深分页偏移上限。 */
    private static final long MAX_OFFSET = 10_000L;

    /** 详情关键词最小长度（Unicode 码点数）；单字关键词在各存储分词下都不可靠命中，故统一拒绝而非静默空结果。 */
    private static final int MIN_DETAIL_KEYWORD_LENGTH = 2;

    /** 详情关键词最大长度（Unicode 码点数）；详情单值上限为 1024 字符，超过该上限的关键词不可能是有意义的检索输入。 */
    private static final int MAX_DETAIL_KEYWORD_LENGTH = 128;

    /** 审计仓储。 */
    private final AuditRepository repository;

    /**
     * 创建查询服务。
     *
     * @param repository 审计仓储
     */
    public DefaultAuditQueryService(AuditRepository repository) {
        this.repository = repository;
    }

    @Override
    public AuditPage findPage(AuditQuery query) {
        if (query == null) {
            throw new BusinessException(AuditErrors.INVALID_PAGE_SIZE, ErrorCategory.VALIDATION,
                    "query: REQUIRED");
        }
        if (query.page() < 1) {
            throw new BusinessException(AuditErrors.INVALID_PAGE, ErrorCategory.VALIDATION,
                    "page: OUT_OF_RANGE");
        }
        if (query.size() < 1 || query.size() > MAX_PAGE_SIZE) {
            throw new BusinessException(AuditErrors.INVALID_PAGE_SIZE, ErrorCategory.VALIDATION,
                    "size: OUT_OF_RANGE");
        }
        if (query.offset() >= MAX_OFFSET) {
            throw new BusinessException(AuditErrors.DEEP_PAGINATION_NOT_SUPPORTED,
                    ErrorCategory.VALIDATION, "page: TOO_DEEP");
        }
        // 详情关键词校验与分页校验同级落在共享服务层，保证 MySQL 与 ES 两模式行为一致；
        // AuditQuery 已做空白规范化，这里只判定长度，不改写关键词内容。
        String detailKeyword = query.detailKeyword();
        if (detailKeyword != null) {
            int length = detailKeyword.codePointCount(0, detailKeyword.length());
            if (length < MIN_DETAIL_KEYWORD_LENGTH || length > MAX_DETAIL_KEYWORD_LENGTH) {
                throw new BusinessException(AuditErrors.INVALID_DETAIL_KEYWORD,
                        ErrorCategory.VALIDATION, "detailKeyword: OUT_OF_RANGE");
            }
        }
        try {
            AuditPage page = repository.findPage(withHashedIdentifiers(query));
            return maskIdentifiers(page);
        } catch (RuntimeException e) {
            log.warn("Audit query failed: exception={}", e.getClass().getSimpleName());
            throw new BusinessException(AuditErrors.QUERY_FAILED, ErrorCategory.DATABASE,
                    "audit query failed");
        }
    }

    @Override
    public Optional<AuditEventView> findById(long eventId) {
        try {
            return repository.findById(eventId).map(this::maskView);
        } catch (RuntimeException e) {
            log.warn("Audit detail query failed: exception={}", e.getClass().getSimpleName());
            throw new BusinessException(AuditErrors.QUERY_FAILED, ErrorCategory.DATABASE,
                    "audit query failed");
        }
    }

    /**
     * 把登录态与追踪标识的原文查询条件摘要后再查仓储，与净化器落库摘要同口径；
     * 调用方仍以原文传入。{@code null} 与空白按摘要工具约定原样透传，仓储对空白不启用过滤，语义不变。
     *
     * @param query 调用方原文查询条件
     * @return 标识已摘要的查询条件
     */
    private AuditQuery withHashedIdentifiers(AuditQuery query) {
        if (query.loginStateId() == null && query.traceId() == null) {
            return query;
        }
        return new AuditQuery(query.occurredFrom(), query.occurredTo(), query.categories(),
                query.actions(), query.outcomes(), query.actorType(), query.actorId(),
                query.targetType(), query.targetId(), query.applicationInstanceId(),
                query.authnSourceInstanceId(), AuditIdentifierDigest.digest(query.loginStateId()),
                AuditIdentifierDigest.digest(query.traceId()), query.ip(), query.resultCode(),
                query.detailKeyword(), query.page(), query.size());
    }

    /**
     * 掩码分页内全部视图的标识字段：仓储映射已掩码时幂等不变，未经仓储映射的视图在此兜底，
     * 保证完整标识不经查询接口返回。
     *
     * @param page 仓储分页结果
     * @return 标识已掩码的分页结果
     */
    private AuditPage maskIdentifiers(AuditPage page) {
        List<AuditEventView> items = page.items().stream().map(this::maskView).toList();
        return new AuditPage(items, page.total(), page.page(), page.size());
    }

    /**
     * 掩码单条视图的登录态与追踪标识，其余字段原样保留。
     *
     * @param view 原视图
     * @return 标识已掩码的视图；两标识均无需掩码时返回原视图
     */
    private AuditEventView maskView(AuditEventView view) {
        String maskedLoginStateId = AuditIdentifierDigest.mask(view.loginStateId());
        String maskedTraceId = AuditIdentifierDigest.mask(view.traceId());
        if (Objects.equals(maskedLoginStateId, view.loginStateId())
                && Objects.equals(maskedTraceId, view.traceId())) {
            return view;
        }
        return new AuditEventView(view.eventId(), view.occurredAt(), view.category(), view.action(),
                view.outcome(), view.actorType(), view.actorId(), view.actorName(), view.targetType(),
                view.targetId(), view.targetName(), view.applicationInstanceId(),
                view.authnSourceInstanceId(), maskedLoginStateId, maskedTraceId, view.ip(),
                view.userAgent(), view.requestPath(), view.resultCode(), view.detailJson());
    }
}
