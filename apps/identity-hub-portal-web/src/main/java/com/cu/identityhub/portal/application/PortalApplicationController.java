package com.cu.identityhub.portal.application;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import com.cu.identityhub.portal.application.dto.PortalApplicationResp;
import com.cu.identityhub.host.file.StoredFileView;
import com.cu.identityhub.portal.file.ImageFileResponses;
import com.cu.identityhub.portal.file.ResolvedIconImage;
import com.cu.identityhub.portal.security.PortalSessionFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/**
 * 门户应用端点：登录后展示已启用应用，并提供磁贴点击的服务端启动跳转，
 * 由门户会话过滤器保护；启动目标只在服务端解析，不下发前端。
 *
 * @author kewen
 * @since 2026-12-11
 */
@RestController
@RequestMapping("/api/portal/v1")
public class PortalApplicationController {

    /** 启动拒绝时回门户首页的地址前缀，后接归一化错误码标记（前端据此提示）。 */
    private static final String PORTAL_HOME_WITH_ERROR = "/frontend/portal/#/?launchError=";

    /** 插件不支持门户启动（或启动配置不可用）时的归一化标记。 */
    private static final String LAUNCH_UNSUPPORTED = "LAUNCH_UNSUPPORTED";

    /** 启动解析遇基础设施故障（DB/缓存等）时的归一化标记，前端统一提示重试。 */
    private static final String LAUNCH_FAILED = "LAUNCH_FAILED";

    /** 诊断日志；基础设施故障的堆栈只进服务端日志，不回显目标地址或配置内容。 */
    private static final Logger log = LoggerFactory.getLogger(PortalApplicationController.class);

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
     * 取回准入应用的有效图片（自定义优先、插件默认兜底，位图内联，支持 ETag 条件请求）。
     * 准入判定在服务层完成：未准入或两者皆无图片时统一返回不存在。
     *
     * @param request    HTTP 请求（会话属性含当前登录人，sub 即工号）
     * @param instanceId 应用实例业务标识
     * @return 图片流或 304
     */
    @GetMapping("/applications/{instanceId}/icon")
    public ResponseEntity<StreamingResponseBody> icon(HttpServletRequest request,
                                                      @PathVariable String instanceId) {
        InternalAppSession session = (InternalAppSession) request.getAttribute(
                PortalSessionFilter.SESSION_ATTRIBUTE);
        String employeeNo = session.getSub();
        ResolvedIconImage resolved = portalApplicationService.resolveIcon(employeeNo, instanceId);
        StoredFileView metadata = resolved.metadata();
        return ImageFileResponses.imageResponse(metadata, outputStream -> {
            if (resolved.isPluginDefault()) {
                outputStream.write(resolved.pluginDefaultBytes());
            } else {
                portalApplicationService.streamIcon(metadata.id(),
                        (file, input) -> input.transferTo(outputStream));
            }
            outputStream.flush();
        }, request);
    }

    /**
     * 启动一个应用：整页 302 到插件给出的启动目标（SP 登录入口或 SAML IdP 发起入口）。
     * 本端点不返回 JSON 目标地址、也不接受请求参数决定跳转方向；拒绝时重定向回门户首页
     * 并携带归一化错误标记，避免把整页导航的用户停在裸错误响应上。启动解析若遇 DB/缓存等
     * 基础设施故障同样回门户并携带通用失败标记，完整堆栈只进服务端日志以便观测告警。
     *
     * @param applicationPluginInstanceId 目标应用实例业务标识
     * @param request HTTP 请求（会话属性含当前登录人，sub 即工号）
     * @param response HTTP 响应（写出 302 跳转）
     * @throws IOException 写出跳转失败时抛出
     */
    @GetMapping("/applications/{applicationPluginInstanceId}/launch")
    public void launchApplication(@PathVariable String applicationPluginInstanceId,
                                  HttpServletRequest request, HttpServletResponse response) throws IOException {
        InternalAppSession session = (InternalAppSession) request.getAttribute(
                PortalSessionFilter.SESSION_ATTRIBUTE);
        final Optional<String> target;
        try {
            target = portalApplicationService.resolveLaunchUrl(
                    applicationPluginInstanceId, session.getSub());
        } catch (BusinessException e) {
            response.sendRedirect(PORTAL_HOME_WITH_ERROR
                    + URLEncoder.encode(e.getCode(), StandardCharsets.UTF_8));
            return;
        } catch (RuntimeException e) {
            // 基础设施故障走全局处理器只会得到裸 JSON 500、把整页导航用户停在错误响应上；
            // 故在此收敛为回门户的通用标记，堆栈留服务端日志保障可观测（不含目标与配置）。
            log.error("Portal launch infrastructure failure: exception={}",
                    e.getClass().getSimpleName(), e);
            response.sendRedirect(PORTAL_HOME_WITH_ERROR
                    + URLEncoder.encode(LAUNCH_FAILED, StandardCharsets.UTF_8));
            return;
        }
        if (target.isEmpty()) {
            response.sendRedirect(PORTAL_HOME_WITH_ERROR
                    + URLEncoder.encode(LAUNCH_UNSUPPORTED, StandardCharsets.UTF_8));
            return;
        }
        response.sendRedirect(target.get());
    }
}
