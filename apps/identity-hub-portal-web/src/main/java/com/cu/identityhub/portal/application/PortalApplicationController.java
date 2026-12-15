package com.cu.identityhub.portal.application;

import com.cu.identityhub.portal.application.dto.PortalApplicationResp;
import com.cu.identityhub.portal.file.ImageFileResponses;
import com.cu.identityhub.portal.security.PortalSessionFilter;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.file.StoredFileView;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/**
 * 门户应用列表端点：登录后展示已启用应用（本期不提供跳转），由门户会话过滤器保护。
 *
 * @author kewen
 * @since 2026-12-11
 */
@RestController
@RequestMapping("/api/portal/v1")
public class PortalApplicationController {

    /** 门户应用服务。 */
    private final PortalApplicationService portalApplicationService;

    /**
     * 构造门户应用控制器。
     *
     * @param portalApplicationService 门户应用服务
     */
    public PortalApplicationController(PortalApplicationService portalApplicationService) {
        this.portalApplicationService = portalApplicationService;
    }

    /**
     * 列出门户可见的应用（当前登录人被准入授权者）。
     *
     * @param request HTTP 请求（会话属性含当前登录人，sub 即工号）
     * @return 当前用户被授权的已启用普通应用列表
     */
    @GetMapping("/applications")
    public ApiResult<List<PortalApplicationResp>> listApplications(HttpServletRequest request) {
        InternalAppSession session = (InternalAppSession) request.getAttribute(
                PortalSessionFilter.SESSION_ATTRIBUTE);
        return ApiResult.ok(portalApplicationService.listApplications(session.getSub()));
    }

    /**
     * 取回准入应用的图标图片（位图内联，支持 ETag 条件请求）。
     * 准入判定在服务层完成：未准入或未配置图标时统一返回不存在。
     *
     * @param request    HTTP 请求（会话属性含当前登录人，sub 即工号）
     * @param instanceId 应用实例业务标识
     * @return 图标图片流或 304
     */
    @GetMapping("/applications/{instanceId}/icon")
    public ResponseEntity<StreamingResponseBody> icon(HttpServletRequest request,
                                                      @PathVariable String instanceId) {
        InternalAppSession session = (InternalAppSession) request.getAttribute(
                PortalSessionFilter.SESSION_ATTRIBUTE);
        String employeeNo = session.getSub();
        StoredFileView metadata = portalApplicationService.iconMetadata(employeeNo, instanceId);
        return ImageFileResponses.imageResponse(metadata, outputStream -> {
            portalApplicationService.streamIcon(employeeNo, instanceId,
                    (file, input) -> input.transferTo(outputStream));
            outputStream.flush();
        }, request);
    }
}
