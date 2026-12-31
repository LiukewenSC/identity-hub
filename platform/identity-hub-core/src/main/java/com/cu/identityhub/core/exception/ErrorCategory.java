package com.cu.identityhub.core.exception;

/**
 * 失败分类：封闭的语义集合，决定普通 API 的 HTTP 状态、默认文案与日志级别。
 * 新增具体错误码时不需要扩展本枚举。
 *
 * @author kewen
 * @since 2026-12-09
 */
public enum ErrorCategory {

    /** 未登录、凭据错误、账号状态异常或会话失效。 */
    AUTHENTICATION(401, "Authentication failed"),
    /** 已认证但无权限。 */
    AUTHORIZATION(403, "Access denied"),
    /** 参数绑定、格式或字段校验失败。 */
    VALIDATION(400, "Invalid request"),
    /** 业务规则失败。 */
    BUSINESS(400, "Request failed"),
    /** 调用方式或请求结构错误。 */
    USAGE(400, "Invalid request"),
    /** 资源不存在。 */
    NOT_FOUND(404, "Resource not found"),
    /** 服务暂不可用。 */
    UNAVAILABLE(503, "Service unavailable"),
    /** 数据库访问失败。 */
    DATABASE(500, "Internal server error"),
    /** 未预期或系统内部故障。 */
    SYSTEM(500, "Internal server error");

    /** 对应 HTTP 状态码。 */
    private final int status;

    /** 未提供专属文案时的安全默认文案。 */
    private final String defaultMessage;

    ErrorCategory(int status, String defaultMessage) {
        this.status = status;
        this.defaultMessage = defaultMessage;
    }

    /** 返回对应 HTTP 状态码。 */
    public int status() {
        return status;
    }

    /** 返回安全默认文案。 */
    public String defaultMessage() {
        return defaultMessage;
    }

    /** 是否为服务端故障，决定日志是否保留堆栈。 */
    public boolean serverFault() {
        return status >= 500;
    }
}
