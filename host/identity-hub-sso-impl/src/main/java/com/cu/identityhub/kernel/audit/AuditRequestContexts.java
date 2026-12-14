package com.cu.identityhub.kernel.audit;

import com.cu.identityhub.host.audit.AuditEventCommand;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 审计请求上下文辅助：从当前 HTTP 请求补齐 IP、User-Agent 与路径。
 *
 * <p>只在请求线程使用；异步投递由审计实现负责，调用方不得把请求对象传入异步任务。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
public final class AuditRequestContexts {

    private AuditRequestContexts() {
    }

    /**
     * 把请求上下文写入审计命令构造器。
     *
     * @param builder 命令构造器
     * @param request 当前请求，可为空
     * @return 原构造器
     */
    public static AuditEventCommand.Builder apply(AuditEventCommand.Builder builder,
                                                  HttpServletRequest request) {
        if (request == null) {
            return builder;
        }
        return builder.ip(clientIp(request))
                .userAgent(request.getHeader("User-Agent"))
                .requestPath(request.getRequestURI());
    }

    /**
     * 取客户端 IP：优先 X-Forwarded-For 首个地址，否则回退 remoteAddr。
     *
     * @param request HTTP 请求
     * @return 客户端 IP
     */
    public static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
