package com.cu.identityhub.admin.audit;

import com.cu.identityhub.admin.audit.dto.AuditEventDetailResp;
import com.cu.identityhub.admin.audit.dto.AuditEventPageResp;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.host.audit.AuditErrors;
import com.cu.identityhub.host.audit.AuditQuery;
import com.cu.identityhub.host.audit.AuditQueryService;
import org.springframework.stereotype.Service;

/**
 * 审计管理读服务：把查询条件转给审计域并映射为管理端响应，不写业务规则。
 *
 * @author kewen
 * @since 2026-12-14
 */
@Service
public class AuditEventAdminService {

    /** 审计查询服务。 */
    private final AuditQueryService queryService;

    /**
     * 创建审计管理读服务。
     *
     * @param queryService 审计查询服务
     */
    public AuditEventAdminService(AuditQueryService queryService) {
        this.queryService = queryService;
    }

    /**
     * 分页查询审计事件。
     *
     * @param query 查询条件
     * @return 分页响应
     */
    public AuditEventPageResp page(AuditQuery query) {
        return AuditEventPageResp.from(queryService.findPage(query));
    }

    /**
     * 查询审计事件详情。
     *
     * @param eventId 事件 ID
     * @return 详情响应
     * @throws BusinessException 事件不存在时抛出
     */
    public AuditEventDetailResp get(long eventId) {
        return queryService.findById(eventId)
                .map(AuditEventDetailResp::from)
                .orElseThrow(() -> new BusinessException(AuditErrors.AUDIT_EVENT_NOT_FOUND,
                        ErrorCategory.NOT_FOUND, "eventId: " + eventId));
    }
}
