package com.cu.identityhub.admin.audit;

import com.cu.identityhub.admin.audit.dto.AuditEventDetailResp;
import com.cu.identityhub.admin.audit.dto.AuditEventPageResp;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.audit.AuditActorType;
import com.cu.identityhub.host.audit.AuditCategory;
import com.cu.identityhub.host.audit.AuditOutcome;
import com.cu.identityhub.host.audit.AuditQuery;
import com.cu.identityhub.admin.security.AdminFunction;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 审计查询接口：结构化过滤与详情读取，由管理端会话过滤器保护。
 *
 * <p>登录审计与操作日志共用同一读接口，通过 {@code category= AUTHN} 或
 * {@code category=ADMIN_OP} 区分视图。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
@RestController
@RequestMapping("/api/admin/v1/audit")
public class AuditEventAdminController {

    /** 审计管理读服务。 */
    private final AuditEventAdminService adminService;

    /**
     * 创建审计查询控制器。
     *
     * @param adminService 审计管理读服务
     */
    public AuditEventAdminController(AuditEventAdminService adminService) {
        this.adminService = adminService;
    }

    /**
     * 分页查询审计事件。
     *
     * @param occurredFrom           发生时间下界
     * @param occurredTo             发生时间上界
     * @param category               类别过滤
     * @param action                 动作过滤
     * @param outcome                结果过滤
     * @param actorType              操作者类型
     * @param actorId                操作者标识
     * @param targetType             目标类型
     * @param targetId               目标标识
     * @param applicationInstanceId  应用实例业务标识
     * @param authnSourceInstanceId  认证源实例业务标识
     * @param loginStateId           登录态标识
     * @param traceId                认证追踪标识
     * @param ip                     客户端 IP
     * @param resultCode             结果码
     * @param detailKeyword          详情关键词，只作用于净化后的详情内容
     * @param page                   页码
     * @param size                   每页条数
     * @return 分页响应
     */
    @GetMapping("/events")
    @AdminFunction(function = "audit", operation = "read")
    public ApiResult<AuditEventPageResp> events(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant occurredFrom,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant occurredTo,
            @RequestParam(required = false) List<AuditCategory> category,
            @RequestParam(required = false) List<String> action,
            @RequestParam(required = false) List<AuditOutcome> outcome,
            @RequestParam(required = false) AuditActorType actorType,
            @RequestParam(required = false) String actorId,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) String targetId,
            @RequestParam(required = false) String applicationInstanceId,
            @RequestParam(required = false) String authnSourceInstanceId,
            @RequestParam(required = false) String loginStateId,
            @RequestParam(required = false) String traceId,
            @RequestParam(required = false) String ip,
            @RequestParam(required = false) String resultCode,
            @RequestParam(required = false) String detailKeyword,
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false, defaultValue = "20") int size) {
        AuditQuery query = AuditQuery.builder()
                .occurredBetween(occurredFrom, occurredTo)
                .categories(category == null ? null : new LinkedHashSet<>(category))
                .actions(action == null ? null : new LinkedHashSet<>(action))
                .outcomes(outcome == null ? null : new LinkedHashSet<>(outcome))
                .actorType(actorType)
                .actorId(actorId)
                .target(targetType, targetId)
                .applicationInstanceId(applicationInstanceId)
                .authnSourceInstanceId(authnSourceInstanceId)
                .loginStateId(loginStateId)
                .traceId(traceId)
                .ip(ip)
                .resultCode(resultCode)
                .detailKeyword(detailKeyword)
                .page(page, size)
                .build();
        return ApiResult.ok(adminService.page(query));
    }

    /**
     * 查询审计事件详情。
     *
     * @param id 事件 ID
     * @return 详情响应
     */
    @GetMapping("/events/{id}")
    @AdminFunction(function = "audit", operation = "read")
    public ApiResult<AuditEventDetailResp> detail(@PathVariable long id) {
        return ApiResult.ok(adminService.get(id));
    }
}
