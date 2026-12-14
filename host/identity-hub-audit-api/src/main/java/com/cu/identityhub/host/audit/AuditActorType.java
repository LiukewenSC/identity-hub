package com.cu.identityhub.host.audit;

/**
 * 审计操作者类型：匿名请求、本地用户、管理员与系统任务。
 *
 * @author kewen
 * @since 2026-12-14
 */
public enum AuditActorType {

    /** 尚未认证的匿名请求。 */
    ANONYMOUS,

    /** 已认证的本地用户。 */
    USER,

    /** 管理端登录用户。 */
    ADMIN,

    /** 系统任务或后台清理。 */
    SYSTEM
}
