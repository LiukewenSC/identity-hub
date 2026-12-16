package com.cu.identityhub.host.audit.internal.query;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.host.audit.AuditErrors;
import com.cu.identityhub.host.audit.AuditEventView;
import com.cu.identityhub.host.audit.AuditPage;
import com.cu.identityhub.host.audit.AuditQuery;
import com.cu.identityhub.host.audit.AuditQueryService;
import com.cu.identityhub.host.audit.internal.repository.AuditRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
            return repository.findPage(query);
        } catch (RuntimeException e) {
            log.warn("Audit query failed: exception={}", e.getClass().getSimpleName());
            throw new BusinessException(AuditErrors.QUERY_FAILED, ErrorCategory.DATABASE,
                    "audit query failed");
        }
    }

    @Override
    public Optional<AuditEventView> findById(long eventId) {
        try {
            return repository.findById(eventId);
        } catch (RuntimeException e) {
            log.warn("Audit detail query failed: exception={}", e.getClass().getSimpleName());
            throw new BusinessException(AuditErrors.QUERY_FAILED, ErrorCategory.DATABASE,
                    "audit query failed");
        }
    }
}
