package com.cu.identityhub.kernel.authentication.api;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import com.cu.identityhub.plugin.authentication.core.AuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.PluginRegistry;
import com.cu.identityhub.plugin.authentication.core.RedirectAuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import com.cu.identityhub.host.audit.AuditActions;
import com.cu.identityhub.host.audit.AuditActorType;
import com.cu.identityhub.host.audit.AuditCategory;
import com.cu.identityhub.host.audit.AuditEventCommand;
import com.cu.identityhub.host.audit.AuditOutcome;
import com.cu.identityhub.host.audit.AuditRecorder;
import com.cu.identityhub.kernel.audit.AuditRequestContexts;
import com.cu.identityhub.plugin.authentication.core.model.RedirectCallbackRequest;
import com.cu.identityhub.kernel.config.AppProperties;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.kernel.authentication.service.AuthenticationCompletionService;
import com.cu.identityhub.kernel.authentication.service.AuthenticationOutcome;
import com.cu.identityhub.kernel.authentication.support.PluginParamsConverter;
import com.cu.identityhub.host.authentication.AuthenticationSourceQueryService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import com.cu.identityhub.host.authentication.error.AuthenticationSourceErrors;

/**
 * 跳转型认证协议回调控制器：按认证源实例分发给对应插件并跳转前端完成页。
 *
 * @author kewen
 * @since 2026-12-05
 */
@RestController
@RequestMapping("/api/bff/v2.0/public/authenticate")
public class RedirectCallbackController {

    /** 回调失败诊断日志；只记录稳定错误码与异常类型，不记录协议材料。 */
    private static final Logger log = LoggerFactory.getLogger(RedirectCallbackController.class);

    /** 认证源实例仓储。 */
    private final AuthenticationSourceQueryService instanceQueryService;

    /** 认证插件注册表。 */
    private final PluginRegistry pluginRegistry;

    /** 前端回调页地址。 */
    private final AppProperties appProperties;

    /** 认证完成编排：轨迹核验、插件求值与轨迹回填的事务边界都在宿主一侧。 */
    private final AuthenticationCompletionService completionService;

    /** 审计记录入口。 */
    private final AuditRecorder auditRecorder;

    public RedirectCallbackController(AuthenticationSourceQueryService instanceQueryService,
                                      PluginRegistry pluginRegistry,
                                      AppProperties appProperties,
                                      AuthenticationCompletionService completionService,
                                      AuditRecorder auditRecorder) {
        this.instanceQueryService = instanceQueryService;
        this.pluginRegistry = pluginRegistry;
        this.appProperties = appProperties;
        this.completionService = completionService;
        this.auditRecorder = auditRecorder;
    }

    /**
     * 接收 GET 协议回调，例如 OIDC 授权码响应。
     *
     * @throws IOException 写回回调响应失败时抛出
     */
    @GetMapping("/{authenticationPluginInstanceId}/callback")
    public void callback(@PathVariable String authenticationPluginInstanceId,
                         @RequestParam Map<String, String> parameters,
                         HttpServletRequest request,
                         HttpServletResponse response) throws IOException {
        handleCallback(authenticationPluginInstanceId, parameters, request, response);
    }

    /**
     * 接收 POST 协议回调，例如 SAML HTTP-POST binding。
     *
     * @throws IOException 写回回调响应失败时抛出
     */
    @PostMapping("/{authenticationPluginInstanceId}/callback")
    public void callbackPost(@PathVariable String authenticationPluginInstanceId,
                             @RequestParam Map<String, String> parameters,
                             HttpServletRequest request,
                             HttpServletResponse response) throws IOException {
        handleCallback(authenticationPluginInstanceId, parameters, request, response);
    }

    private void handleCallback(String authenticationPluginInstanceId, Map<String, String> parameters,
                                HttpServletRequest request, HttpServletResponse response) throws IOException {
        RedirectAuthenticationPlugin plugin = null;
        AuthenticationPluginInstanceBo auth = null;
        try {
            AuthenticationPluginInstanceBo loadedAuth = instanceQueryService.findByIdIncludingDisabled(authenticationPluginInstanceId)
                    .orElseThrow(() -> new BusinessException(AuthenticationSourceErrors.AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND,
                            "Authentication plugin instance not found: " + authenticationPluginInstanceId));
            auth = loadedAuth;
            if (!loadedAuth.isEnabled()) {
                throw new BusinessException(AuthenticationSourceErrors.AUTHENTICATION_PLUGIN_INSTANCE_DISABLED);
            }
            AuthenticationPlugin authenticationPlugin = pluginRegistry
                    .findByAuthenticationPluginId(loadedAuth.getAuthenticationPluginId())
                    .orElseThrow(() -> new BusinessException(AuthenticationSourceErrors.PLUGIN_NOT_FOUND,
                            "Plugin not found: " + loadedAuth.getAuthenticationPluginId()));
            if (!(authenticationPlugin instanceof RedirectAuthenticationPlugin redirectPlugin)) {
                throw new BusinessException(AuthenticationSourceErrors.PLUGIN_TYPE_MISMATCH);
            }
            plugin = redirectPlugin;
            // 两阶段回调与轨迹回填由宿主编排服务在同一事务内完成。
            AuthenticationOutcome outcome = completionService.completeRedirect(
                    redirectPlugin, auth, parameters, readCookies(request));
            record(AuditActions.AUTHN_REDIRECT_SUCCEEDED, AuditOutcome.SUCCESS, auth,
                    authenticationPluginInstanceId,
                    outcome.traceId(), outcome.loginStateId(), outcome.result().principal().userId(),
                    request, null);
            redirect(response, redirectUrl(null, outcome.loginStateId(), outcome.traceId()), plugin);
        } catch (AuthenticationException e) {
            log.warn("Authentication callback failed: code={}, exception={}",
                    e.getCode(), e.getClass().getSimpleName());
            record(AuditActions.AUTHN_REDIRECT_FAILED, AuditOutcome.FAILURE, auth,
                    authenticationPluginInstanceId,
                    resolveTraceIdForAudit(plugin, auth, parameters, request),
                    null, null, request, e.getCode());
            redirect(response, redirectUrl(e.getCode(), null, null), plugin);
        } catch (BusinessException e) {
            log.warn("Authentication callback failed: code={}, exception={}",
                    e.getCode(), e.getClass().getSimpleName());
            record(AuditActions.AUTHN_REDIRECT_FAILED, AuditOutcome.FAILURE, auth,
                    authenticationPluginInstanceId,
                    resolveTraceIdForAudit(plugin, auth, parameters, request),
                    null, null, request, e.getCode());
            redirect(response, redirectUrl(e.getCode(), null, null), plugin);
        } catch (RuntimeException e) {
            log.error("Authentication callback failed unexpectedly: exception={}",
                    e.getClass().getSimpleName());
            record(AuditActions.AUTHN_REDIRECT_FAILED, AuditOutcome.FAILURE, auth,
                    authenticationPluginInstanceId,
                    resolveTraceIdForAudit(plugin, auth, parameters, request),
                    null, null, request, AuthenticationPluginErrors.AUTHENTICATION_FAILED.code());
            redirect(response, redirectUrl(AuthenticationPluginErrors.AUTHENTICATION_FAILED.code(), null, null), plugin);
        }
    }

    /**
     * 失败审计的轨迹回填：completion 层已解析出 traceId 但不随异常带出，
     * 此处借只读的 resolveTraceId（契约保证不消费状态）再解析一次补齐；失败即空。
     */
    private String resolveTraceIdForAudit(RedirectAuthenticationPlugin plugin,
                                          AuthenticationPluginInstanceBo auth,
                                          Map<String, String> parameters,
                                          HttpServletRequest request) {
        if (plugin == null || auth == null) {
            return null;
        }
        try {
            RedirectCallbackRequest callbackRequest = new RedirectCallbackRequest(
                    PluginParamsConverter.toAuthenticationPluginInstanceView(auth),
                    parameters, readCookies(request));
            return plugin.resolveTraceId(callbackRequest).orElse(null);
        } catch (RuntimeException e) {
            log.warn("Failed to resolve traceId for audit: exception={}", e.getClass().getSimpleName());
            return null;
        }
    }

    /** 记录跳转型认证事件；整体兜底，插件未加载时仍按路径来源记录。 */
    private void record(String action, AuditOutcome outcome, AuthenticationPluginInstanceBo auth,
                        String fallbackAuthnSourceInstanceId,
                        String traceId, String loginStateId, Long userId,
                        HttpServletRequest request, String resultCode) {
        try {
            if (auditRecorder == null) {
                return;
            }
            String userIdText = userId == null ? null : String.valueOf(userId);
            AuditEventCommand.Builder builder = AuditEventCommand.builder()
                    .category(AuditCategory.AUTHN)
                    .action(action)
                    .outcome(outcome)
                    .actor(userId == null ? AuditActorType.ANONYMOUS : AuditActorType.USER, userIdText, null)
                    .target("USER", userIdText, null)
                    .authnSourceInstanceId(auth == null ? fallbackAuthnSourceInstanceId
                            : auth.getAuthenticationPluginInstanceId())
                    .loginStateId(loginStateId)
                    .traceId(traceId)
                    .resultCode(resultCode);
            AuditRequestContexts.apply(builder, request);
            auditRecorder.record(builder.build());
        } catch (Throwable e) {
            log.warn("Audit event ignored: action={}, exception={}", action, e.getClass().getSimpleName());
        }
    }

    /** 清理插件声明的浏览器绑定 Cookie，不返回协议材料。 */
    private void redirect(HttpServletResponse response, String url, RedirectAuthenticationPlugin plugin)
            throws IOException {
        if (plugin != null && plugin.callbackCookieName() != null) {
            Cookie stateCookie = new Cookie(plugin.callbackCookieName(), "");
            stateCookie.setPath("/");
            stateCookie.setMaxAge(0);
            stateCookie.setAttribute("SameSite", "Lax");
            response.addCookie(stateCookie);
        }
        response.sendRedirect(url);
    }

    /** 构造前端 Hash 路由回调地址，成功时携带流程 ID，失败时仅携带错误码。 */
    private String redirectUrl(String error, String loginStateId, String traceId) {
        UriComponentsBuilder fragment = UriComponentsBuilder.fromPath("/auth/callback");
        if (error != null) {
            fragment.queryParam("error", error);
        } else {
            fragment.queryParam("loginStateId", loginStateId)
                    .queryParam("traceId", traceId);
        }
        return UriComponentsBuilder.fromUriString(appProperties.getFrontendBaseUrl())
                .fragment(fragment.build().encode().toUriString())
                .build()
                .toUriString();
    }

    private Map<String, String> readCookies(HttpServletRequest request) {
        Map<String, String> cookies = new HashMap<>();
        Cookie[] values = request.getCookies();
        if (values != null) {
            for (Cookie cookie : values) {
                cookies.put(cookie.getName(), cookie.getValue());
            }
        }
        return cookies;
    }
}
