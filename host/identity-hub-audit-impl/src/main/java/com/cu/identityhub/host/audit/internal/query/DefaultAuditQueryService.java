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
