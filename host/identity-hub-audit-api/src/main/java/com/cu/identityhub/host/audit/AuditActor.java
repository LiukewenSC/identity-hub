package com.cu.identityhub.host.audit;

/**
 * 审计操作者快照：由管理端会话过滤器写入请求属性，供审计 Web 拦截器读取，避免审计实现依赖管理端类型。
 *
 * @param type 操作者类型
 * @param id   操作者标识
 * @param name 操作者展示名
 * @author kewen
 * @since 2026-12-14
 */
public record AuditActor(AuditActorType type, String id, String name) {

    /**
     * 校验操作者类型。
     */
    public AuditActor {
        if (type == null) {
            throw new IllegalArgumentException("type is required");
        }
    }
}
