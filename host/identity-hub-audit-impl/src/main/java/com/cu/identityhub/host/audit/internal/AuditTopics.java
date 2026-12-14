package com.cu.identityhub.host.audit.internal;

/**
 * 审计消息主题常量。
 *
 * @author kewen
 * @since 2026-12-14
 */
public final class AuditTopics {

    /** 审计事件主题；载荷不兼容时启用新版本主题。 */
    public static final String EVENT_V1 = "audit.event.v1";

    private AuditTopics() {
    }
}
