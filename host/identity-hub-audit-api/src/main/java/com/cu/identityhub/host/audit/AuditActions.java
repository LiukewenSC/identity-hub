package com.cu.identityhub.host.audit;

/**
 * 审计动作常量：认证、会话与应用准入使用稳定动作名，供埋点与文档共享。
 *
 * <p>管理操作的动作名以 {@code admin.<resource>.<verb>} 约定落在各管理端适配处，
 * 由设计文档的事件清单统一维护。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
public final class AuditActions {

    /** 凭据型插件认证成功（宿主完成轨迹回填前）。 */
    public static final String AUTHN_CREDENTIAL_SUCCEEDED = "authn.credential.succeeded";
    /** 凭据型插件认证失败。 */
    public static final String AUTHN_CREDENTIAL_FAILED = "authn.credential.failed";
    /** 跳转型插件回调认证成功。 */
    public static final String AUTHN_REDIRECT_SUCCEEDED = "authn.redirect.succeeded";
    /** 跳转型插件回调认证失败。 */
    public static final String AUTHN_REDIRECT_FAILED = "authn.redirect.failed";
    /** 第一步认证成功。 */
    public static final String AUTHN_FIRST_FACTOR_SUCCEEDED = "authn.first_factor.succeeded";
    /** 第一步认证失败。 */
    public static final String AUTHN_FIRST_FACTOR_FAILED = "authn.first_factor.failed";
    /** 第二步认证成功。 */
    public static final String AUTHN_SECOND_FACTOR_SUCCEEDED = "authn.second_factor.succeeded";
    /** 第二步认证失败。 */
    public static final String AUTHN_SECOND_FACTOR_FAILED = "authn.second_factor.failed";
    /** 验证码发送。 */
    public static final String AUTHN_CODE_SENT = "authn.code.sent";
    /** 撤销第一步认证。 */
    public static final String AUTHN_STEP1_UNDONE = "authn.step1.undone";
    /** 触发强制改密。 */
    public static final String AUTHN_PASSWORD_CHANGE_REQUIRED = "authn.password_change.required";
    /** 完成强制改密。 */
    public static final String AUTHN_PASSWORD_CHANGE_COMPLETED = "authn.password_change.completed";
    /** 登录完成并建立会话。 */
    public static final String AUTHN_LOGIN_COMPLETED = "authn.login.completed";
    /** 复用已有 SSO 会话。 */
    public static final String AUTHN_SESSION_REUSED = "authn.session.reused";
    /** 用户登出。 */
    public static final String AUTHN_LOGOUT = "authn.logout";

    /** 账号状态拒绝（禁用、锁定、归档、临时锁定）。 */
    public static final String SESSION_ACCOUNT_REJECTED = "session.account.rejected";
    /** 登录失败计数达阈值自动锁定。 */
    public static final String SESSION_AUTO_LOCKED = "session.auto_locked";
    /** 管理员解除自动锁定。 */
    public static final String SESSION_UNLOCKED = "session.unlocked";

    /** 应用准入拒绝。 */
    public static final String APP_ACCESS_DENIED = "app.access.denied";
    /** 应用授权放行并签发协议结果。 */
    public static final String APP_AUTHORIZATION_ISSUED = "app.authorization.issued";

    private AuditActions() {
    }
}
