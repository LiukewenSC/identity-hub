package com.cu.identityhub.host.audit.internal.web;

import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.core.exception.IdentityHubException;
import com.cu.identityhub.host.audit.AuditActor;
import com.cu.identityhub.host.audit.AuditActorType;
import com.cu.identityhub.host.audit.AuditCategory;
import com.cu.identityhub.host.audit.AuditEventCommand;
import com.cu.identityhub.host.audit.AuditOutcome;
import com.cu.identityhub.host.audit.AuditRecorder;
import com.cu.identityhub.host.audit.AuditRequestAttributes;
import com.cu.identityhub.host.audit.Audited;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.AsyncHandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import java.util.Map;

/**
 * 管理操作审计 Web 拦截器：在 MVC 控制器分派线程上固化操作者与请求快照，在请求完成后记录结果。
 *
 * <p>相比 AOP，本拦截器直接绑定 Controller 的 HandlerMethod 生命周期，不依赖
 * RequestContextHolder；MVC 异步分派时复用首次请求保存的不可变快照，不会在异步线程上
 * 读取请求线程上下文。失败结果码由全局异常处理写入请求属性，成功路径不写。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
public class AuditWebInterceptor implements AsyncHandlerInterceptor {

    /** 诊断日志；只记录动作与异常类。 */
    private static final Logger log = LoggerFactory.getLogger(AuditWebInterceptor.class);

    /** 待记录审计快照的请求属性键；异步分派时防止重复创建或重复记录。 */
    private static final String PENDING_ATTRIBUTE = AuditWebInterceptor.class.getName() + ".pending";

    /** 审计记录入口。 */
    private final AuditRecorder recorder;

    /**
     * 创建审计 Web 拦截器。
     *
     * @param recorder 审计记录入口
     */
    public AuditWebInterceptor(AuditRecorder recorder) {
        this.recorder = recorder;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        Audited audited = AnnotatedElementUtils.findMergedAnnotation(
                handlerMethod.getMethod(), Audited.class);
        if (audited == null || request.getAttribute(PENDING_ATTRIBUTE) != null) {
            return true;
        }
        AuditActor actor = request.getAttribute(AuditRequestAttributes.ACTOR) instanceof AuditActor value
                ? value
                : new AuditActor(AuditActorType.SYSTEM, null, null);
        PendingAudit pending = new PendingAudit(
                audited.category(),
                audited.action(),
                audited.targetType(),
                targetId(request, audited.targetIdParam()),
                actor,
                clientIp(request),
                request.getHeader("User-Agent"),
                request.getRequestURI());
        request.setAttribute(PENDING_ATTRIBUTE, pending);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception exception) {
        Object value = request.getAttribute(PENDING_ATTRIBUTE);
        if (!(value instanceof PendingAudit pending)) {
            return;
        }
        request.removeAttribute(PENDING_ATTRIBUTE);

        String resultCode = (String) request.getAttribute(AuditRequestAttributes.RESULT_CODE);
        AuditOutcome outcome = AuditOutcome.SUCCESS;
        if (resultCode != null) {
            outcome = AuditOutcome.FAILURE;
        } else if (exception != null) {
            outcome = AuditOutcome.FAILURE;
            resultCode = resultCode(exception);
        } else if (response.getStatus() >= 400) {
            outcome = AuditOutcome.FAILURE;
            resultCode = response.getStatus() >= 500
                    ? CommonErrors.INTERNAL_ERROR.code()
                    : CommonErrors.BAD_REQUEST.code();
        }
        record(pending, outcome, resultCode);
    }

    private void record(PendingAudit pending, AuditOutcome outcome, String resultCode) {
        try {
            recorder.record(AuditEventCommand.builder()
                    .category(pending.category())
                    .action(pending.action())
                    .outcome(outcome)
                    .actor(pending.actor().type(), pending.actor().id(), pending.actor().name())
                    .target(pending.targetType(), pending.targetId(), null)
                    .ip(pending.ip())
                    .userAgent(pending.userAgent())
                    .requestPath(pending.requestPath())
                    .resultCode(resultCode)
                    .build());
        } catch (RuntimeException e) {
            log.warn("Failed to build web audit event: action={}, exception={}",
                    pending.action(), e.getClass().getSimpleName());
        }
    }

    private String resultCode(Exception exception) {
        if (exception instanceof IdentityHubException identityHubException) {
            return identityHubException.getCode();
        }
        return CommonErrors.INTERNAL_ERROR.code();
    }

    private String targetId(HttpServletRequest request, String configuredParameter) {
        String parameter = configuredParameter == null || configuredParameter.isBlank()
                ? "id"
                : configuredParameter;
        Object value = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        if (value instanceof Map<?, ?> variables) {
            Object targetId = variables.get(parameter);
            if (targetId != null) {
                return String.valueOf(targetId);
            }
        }
        return request.getParameter(parameter);
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    /**
     * 控制器分派时固化的审计快照；后续异步线程只读该对象。
     *
     * @param category   事件类别
     * @param action     动作名
     * @param targetType 目标类型
     * @param targetId   目标标识
     * @param actor      操作者快照
     * @param ip         客户端 IP
     * @param userAgent  User-Agent
     * @param requestPath 请求路径
     */
    private record PendingAudit(
            AuditCategory category,
            String action,
            String targetType,
            String targetId,
            AuditActor actor,
            String ip,
            String userAgent,
            String requestPath) {
    }
}
