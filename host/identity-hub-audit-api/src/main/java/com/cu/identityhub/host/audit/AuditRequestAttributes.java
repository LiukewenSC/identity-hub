package com.cu.identityhub.host.audit;

/**
 * 审计请求属性键：管理端过滤器与审计 Web 拦截器共享，避免审计实现依赖管理端类型。
 *
 * @author kewen
 * @since 2026-12-14
 */
public final class AuditRequestAttributes {

    /** 当前请求的审计操作者快照。 */
    public static final String ACTOR = "identityHubAuditActor";

    /** 全局异常处理写入的稳定结果码，供 Web 审计拦截器在请求完成时读取。 */
    public static final String RESULT_CODE = "identityHubAuditResultCode";

    private AuditRequestAttributes() {
    }
}
