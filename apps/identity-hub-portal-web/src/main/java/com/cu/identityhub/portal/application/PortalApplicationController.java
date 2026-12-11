package com.cu.identityhub.portal.application;

import com.cu.identityhub.portal.application.dto.PortalApplicationResp;
import com.cu.identityhub.portal.security.PortalSessionFilter;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import com.cu.identityhub.core.web.ApiResult;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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
}
