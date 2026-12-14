package com.cu.identityhub.host.audit;

/**
 * 审计事件类别：按被观察的认证系统行为划分，用于查询过滤和管理端分页。
 *
 * @author kewen
 * @since 2026-12-14
 */
public enum AuditCategory {

    /** 认证事件：认证步骤、验证码、改密、登录完成、登出。 */
    AUTHN,

    /** 会话与账号事件：账号拒绝、自动锁定、解锁。 */
    SESSION,

    /** 应用准入事件：准入拒绝与授权放行。 */
    APP_ACCESS,

    /** 管理操作事件：管理端写操作。 */
    ADMIN_OP
}
