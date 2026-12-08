package com.cu.sso.server.exception;

/**
 * 统一业务错误码：code 用于 API 响应的 errorCode 字段与前端判断，
 * message 为默认英文提示。OAuth 相关错误码沿用 OAuth2 标准的
 * invalid_client、invalid_grant 等取值。
 *
 * @author kewen
 * @since 2026-11-26
 */
public enum ErrorCode {
    /** 登录态不存在、已过期或无法加载。 */
    INVALID_LOGIN_STATE("INVALID_LOGIN_STATE", "Invalid login state or login state expired"),
    /** 登录态已完成一次性消费（stage=FINISHED），不能再次操作。 */
    LOGIN_STATE_ALREADY_FINISHED("LOGIN_STATE_ALREADY_FINISHED", "Login state already finished"),
    /** 登录态 ID 格式非法（例如缺少 LS_ 前缀）。 */
    INVALID_LOGIN_STATE_FORMAT("INVALID_LOGIN_STATE_FORMAT", "Invalid login state ID format"),
    /** 请求携带的会话与登录态绑定的会话不一致。 */
    SESSION_BINDING_MISMATCH("SESSION_BINDING_MISMATCH", "Session binding mismatch"),
    /** 登录态绑定的登录会话不存在或已过期。 */
    SESSION_NOT_FOUND("SESSION_NOT_FOUND", "Bound session not found or expired"),
    /** sp_code 解密失败或其中的 JSON 载荷无法解析。 */
    INVALID_SP_CODE("INVALID_SP_CODE", "Invalid or corrupted SP code"),
    /** 当前登录阶段不允许该操作。 */
    STAGE_NOT_ALLOWED("STAGE_NOT_ALLOWED", "Current stage does not allow this operation"),
    /** 目标应用不存在。 */
    APP_NOT_FOUND("APP_NOT_FOUND", "Application not found"),
    /** 应用实例引用的应用插件未注册。 */
    APPLICATION_PLUGIN_NOT_FOUND("APPLICATION_PLUGIN_NOT_FOUND", "Application plugin not found"),
    /** 认证源不存在。 */
    AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND("AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND", "Authentication plugin instance not found"),
    /** 认证源已停用。 */
    AUTHENTICATION_PLUGIN_INSTANCE_DISABLED("AUTHENTICATION_PLUGIN_INSTANCE_DISABLED", "Authentication plugin instance is disabled"),
    /** 认证源不在当前登录态要求的认证源白名单内。 */
    AUTHENTICATION_PLUGIN_INSTANCE_NOT_IN_WHITELIST("AUTHENTICATION_PLUGIN_INSTANCE_NOT_IN_WHITELIST", "Authentication plugin instance not in allowed whitelist"),
    /** 认证源实例或插件配置非法。 */
    INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG("INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG", "Invalid authentication plugin instance configuration"),
    /** 按认证类型未找到已注册的认证插件。 */
    PLUGIN_NOT_FOUND("PLUGIN_NOT_FOUND", "Authentication plugin not found"),
    /** 插件不是内联认证插件，不能通过内联接口调用。 */
    PLUGIN_TYPE_MISMATCH("PLUGIN_TYPE_MISMATCH", "Plugin does not support inline authentication"),
    /** 统一认证端点的凭据类型或必填字段非法。 */
    INVALID_CREDENTIAL("INVALID_CREDENTIAL", "Invalid authentication credential"),
    /** traceId 不存在或已过期。 */
    LOGIN_TRACE_ID_EXPIRED("LOGIN_TRACE_ID_EXPIRED", "Trace ID expired or not found"),
    /** trace 不属于当前登录态。 */
    TRACE_NOT_MATCH_LOGIN_STATE("TRACE_NOT_MATCH_LOGIN_STATE", "Trace does not belong to this login state"),
    /** trace 已被消费；一次性凭据的重复使用会被拒绝。 */
    TRACE_ALREADY_CONSUMED("TRACE_ALREADY_CONSUMED", "Trace has already been consumed"),
    /** 认证插件返回认证失败。 */
    AUTHENTICATION_FAILED("AUTHENTICATION_FAILED", "Authentication failed"),
    /** 用户不存在。 */
    USER_NOT_FOUND("USER_NOT_FOUND", "User not found"),
    /** 用户已被锁定。 */
    USER_IS_LOCKED("USER_IS_LOCKED", "User is locked"),
    /** 用户未启用。 */
    USER_IS_NOT_ENABLED("USER_IS_NOT_ENABLED", "User is not enabled"),
    /** 用户已归档。 */
    USER_IS_ARCHIVED("USER_IS_ARCHIVED", "User is archived"),
    /** 密码错误。 */
    USER_ERROR_PASSWORD("USER_ERROR_PASSWORD", "Incorrect password"),
    /** 密码凭据已停用。 */
    USER_CREDENTIAL_DISABLED("USER_CREDENTIAL_DISABLED", "Password credential is disabled"),
    /** 工号、用户名、邮箱或手机号已存在。 */
    USER_ALREADY_EXISTS("USER_ALREADY_EXISTS", "User already exists"),
    /** 部门不存在。 */
    DEPARTMENT_NOT_FOUND("DEPARTMENT_NOT_FOUND", "Department not found"),
    /** 部门编码或同级名称已存在。 */
    DEPARTMENT_ALREADY_EXISTS("DEPARTMENT_ALREADY_EXISTS", "Department already exists"),
    /** 部门仍有子部门。 */
    DEPARTMENT_HAS_CHILDREN("DEPARTMENT_HAS_CHILDREN", "Department still has children"),
    /** 部门仍有关联用户。 */
    DEPARTMENT_HAS_USERS("DEPARTMENT_HAS_USERS", "Department still has users"),
    /** 主部门缺失或不在提交的部门集合中。 */
    INVALID_PRIMARY_DEPARTMENT("INVALID_PRIMARY_DEPARTMENT", "Invalid primary department"),
    /** 同一用户重复分配同一部门。 */
    DUPLICATE_DEPARTMENT_ASSIGNMENT("DUPLICATE_DEPARTMENT_ASSIGNMENT", "Duplicate department assignment"),
    /** 部门移动会形成环。 */
    DEPARTMENT_CYCLE("DEPARTMENT_CYCLE", "Department hierarchy would contain a cycle"),
    /** 根部门不允许移动、归档或修改编码。 */
    ROOT_DEPARTMENT_IMMUTABLE("ROOT_DEPARTMENT_IMMUTABLE", "Root department cannot be changed"),
    /** 用户字段校验失败。 */
    INVALID_USER_FIELD("INVALID_USER_FIELD", "Invalid user field"),
    /** 部门字段校验失败。 */
    INVALID_DEPARTMENT_FIELD("INVALID_DEPARTMENT_FIELD", "Invalid department field"),
    /** 验证码错误。 */
    VERIFICATION_CODE_INVALID("VERIFICATION_CODE_INVALID", "Invalid verification code"),
    /** 验证码已过期。 */
    VERIFICATION_CODE_EXPIRED("VERIFICATION_CODE_EXPIRED", "Verification code expired"),
    /** 验证码错误尝试次数超限。 */
    VERIFICATION_CODE_ATTEMPTS_EXCEEDED("VERIFICATION_CODE_ATTEMPTS_EXCEEDED", "Too many verification attempts"),
    /** 验证码重发过于频繁。 */
    VERIFICATION_CODE_RESEND_TOO_SOON("VERIFICATION_CODE_RESEND_TOO_SOON", "Verification code sent too recently"),
    /** 验证码邮件发送失败。 */
    EMAIL_SEND_FAILED("EMAIL_SEND_FAILED", "Failed to send verification email"),
    /** 邮箱地址格式非法。 */
    INVALID_EMAIL_ADDRESS("INVALID_EMAIL_ADDRESS", "Invalid email address"),
    /** 手机号格式非法。 */
    INVALID_PHONE_NUMBER("INVALID_PHONE_NUMBER", "Invalid phone number"),
    /** 短信发送失败。 */
    SMS_SEND_FAILED("SMS_SEND_FAILED", "Failed to send verification SMS"),
    /** 短信发送限额耗尽。 */
    SMS_SEND_LIMIT_EXCEEDED("SMS_SEND_LIMIT_EXCEEDED", "SMS send limit exceeded"),
    /** 应用权限校验未通过；当前应用权限校验尚未实现，全仓无引用，属预留错误码。 */
    APPLICATION_PERMISSION_DENIED("APPLICATION_PERMISSION_DENIED", "Application permission denied"),
    /** CSRF 令牌缺失或与服务端不一致。 */
    INVALID_CSRF_TOKEN("INVALID_CSRF_TOKEN", "Invalid CSRF token"),
    /** OAuth2 客户端凭据无效（标准错误码）。 */
    INVALID_CLIENT("invalid_client", "Invalid client credentials"),
    /** OAuth2 授权码无效或已过期（标准错误码）。 */
    INVALID_GRANT("invalid_grant", "Invalid or expired authorization code"),
    /** OAuth2 Access Token 无效（标准错误码）。 */
    INVALID_TOKEN("invalid_token", "Invalid access token"),
    /** 不支持的 OAuth2 grant_type。 */
    UNSUPPORTED_GRANT_TYPE("unsupported_grant_type", "Unsupported grant type"),
    /** 缺少必需参数。 */
    MISSING_PARAMS("MISSING_PARAMS", "Missing required parameters"),
    /** OIDC Discovery 获取或 issuer 校验失败。 */
    OIDC_DISCOVERY_FAILED("OIDC_DISCOVERY_FAILED", "OIDC discovery failed"),
    /** OIDC JWKS 获取或解析失败。 */
    OIDC_JWKS_FAILED("OIDC_JWKS_FAILED", "OIDC JWKS failed"),
    /** OIDC 授权码交换失败。 */
    OIDC_TOKEN_EXCHANGE_FAILED("OIDC_TOKEN_EXCHANGE_FAILED", "OIDC token exchange failed"),
    /** OIDC state 无效、过期或已消费。 */
    OIDC_INVALID_STATE("OIDC_INVALID_STATE", "Invalid or expired OIDC state"),
    /** 通用协议状态无效，例如 SAML RelayState/Cookie 不匹配或协议上下文已被消费。 */
    INVALID_PROTOCOL_STATE("INVALID_PROTOCOL_STATE", "Invalid or expired authentication protocol state"),
    /** OIDC ID Token 校验失败。 */
    OIDC_INVALID_ID_TOKEN("OIDC_INVALID_ID_TOKEN", "Invalid OIDC ID token"),
    /** 管理接口未配置令牌，整体禁用。 */
    ADMIN_API_DISABLED("ADMIN_API_DISABLED", "Admin API is disabled"),
    /** 管理令牌缺失或不匹配。 */
    INVALID_ADMIN_TOKEN("INVALID_ADMIN_TOKEN", "Invalid admin token"),
    /** 认证源业务标识已存在。 */
    AUTHENTICATION_SOURCE_ALREADY_EXISTS("AUTHENTICATION_SOURCE_ALREADY_EXISTS", "Authentication source already exists"),
    /** 认证源业务标识格式非法。 */
    INVALID_AUTHENTICATION_SOURCE_ID("INVALID_AUTHENTICATION_SOURCE_ID", "Invalid authentication source ID"),
    /** 应用插件实例不存在。 */
    APPLICATION_PLUGIN_INSTANCE_NOT_FOUND("APPLICATION_PLUGIN_INSTANCE_NOT_FOUND", "Application plugin instance not found"),
    /** 应用插件实例业务标识已存在。 */
    APPLICATION_PLUGIN_INSTANCE_ALREADY_EXISTS("APPLICATION_PLUGIN_INSTANCE_ALREADY_EXISTS", "Application plugin instance already exists"),
    /** 应用插件实例业务标识格式非法。 */
    INVALID_APPLICATION_PLUGIN_INSTANCE_ID("INVALID_APPLICATION_PLUGIN_INSTANCE_ID", "Invalid application plugin instance ID"),
    /** 应用插件实例配置非法。 */
    INVALID_APPLICATION_PLUGIN_INSTANCE_CONFIG("INVALID_APPLICATION_PLUGIN_INSTANCE_CONFIG", "Invalid application plugin instance configuration"),
    /** 应用插件实例已停用，当前操作不允许。 */
    APPLICATION_PLUGIN_INSTANCE_DISABLED("APPLICATION_PLUGIN_INSTANCE_DISABLED", "Application plugin instance is disabled"),
    /** 通知插件未注册。 */
    NOTIFICATION_PLUGIN_NOT_FOUND("NOTIFICATION_PLUGIN_NOT_FOUND", "Notification plugin not found"),
    /** 通知源实例不存在。 */
    NOTIFICATION_SOURCE_NOT_FOUND("NOTIFICATION_SOURCE_NOT_FOUND", "Notification source not found"),
    /** 通知源实例业务标识已存在。 */
    NOTIFICATION_SOURCE_ALREADY_EXISTS("NOTIFICATION_SOURCE_ALREADY_EXISTS", "Notification source already exists"),
    /** 通知源实例业务标识格式非法。 */
    INVALID_NOTIFICATION_SOURCE_ID("INVALID_NOTIFICATION_SOURCE_ID", "Invalid notification source ID"),
    /** 通知源实例配置非法。 */
    INVALID_NOTIFICATION_SOURCE_CONFIG("INVALID_NOTIFICATION_SOURCE_CONFIG", "Invalid notification source configuration"),
    /** 同一通知插件已有启用实例，不能再次启用。 */
    NOTIFICATION_SOURCE_ALREADY_ENABLED("NOTIFICATION_SOURCE_ALREADY_ENABLED", "Another notification source of this plugin is already enabled"),
    /** 指定插件当前没有启用实例。 */
    NOTIFICATION_SOURCE_NOT_ENABLED("NOTIFICATION_SOURCE_NOT_ENABLED", "Notification source is not enabled"),
    /** 未配置全局默认通知插件。 */
    NOTIFICATION_DEFAULT_NOT_CONFIGURED("NOTIFICATION_DEFAULT_NOT_CONFIGURED", "Default notification source is not configured"),
    /** 通知发送失败。 */
    NOTIFICATION_SEND_FAILED("NOTIFICATION_SEND_FAILED", "Failed to send notification"),
    /** 通知插件未实现请求的通知类别。 */
    NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED("NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED", "Notification plugin does not support the requested category"),
    /** 系统通知默认收件人未配置。 */
    NOTIFICATION_SYSTEM_RECIPIENT_NOT_CONFIGURED("NOTIFICATION_SYSTEM_RECIPIENT_NOT_CONFIGURED", "System notification recipient is not configured"),
    /** 通知收件人格式非法。 */
    INVALID_NOTIFICATION_RECIPIENT("INVALID_NOTIFICATION_RECIPIENT", "Invalid notification recipient"),
    /** 服务内部错误。 */
    INTERNAL_ERROR("INTERNAL_ERROR", "Internal server error");

    /** 响应中使用的错误码字符串。 */
    private final String code;

    /** 错误码的默认英文提示语。 */
    private final String message;

    /** 绑定错误码字符串与默认提示语。 */
    ErrorCode(String code, String message) {
        this.code = code;
        this.message = message;
    }

    public String getCode() { return code; }
    public String getMessage() { return message; }
}
