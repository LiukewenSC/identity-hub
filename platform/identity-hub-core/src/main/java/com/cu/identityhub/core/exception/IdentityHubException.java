package com.cu.identityhub.core.exception;

/**
 * 统一异常基类：携带稳定错误定义、失败分类与仅供日志的诊断细节。
 * 普通 API 的 HTTP 状态与对外文案由宿主 GlobalExceptionHandler 统一转换。
 *
 * @author kewen
 * @since 2026-12-09
 */
public abstract class IdentityHubException extends RuntimeException {

    /** 稳定错误定义。 */
    private final ErrorDefinition definition;

    /** 失败分类。 */
    private final ErrorCategory category;

    /** 仅供日志的诊断细节；不直接作为对外文案。 */
    private final String detail;

    /**
     * 使用错误定义与分类构造异常。
     *
     * @param definition 错误定义
     * @param category   失败分类
     */
    protected IdentityHubException(ErrorDefinition definition, ErrorCategory category) {
        this(definition, category, null, null);
    }

    /**
     * 使用错误定义、分类与诊断细节构造异常。
     *
     * @param definition 错误定义
     * @param category   失败分类
     * @param detail     仅供日志的诊断细节
     */
    protected IdentityHubException(ErrorDefinition definition, ErrorCategory category, String detail) {
        this(definition, category, detail, null);
    }

    /**
     * 使用错误定义、分类、诊断细节与原因构造异常。
     *
     * @param definition 错误定义
     * @param category   失败分类
     * @param detail     仅供日志的诊断细节
     * @param cause      原始异常
     */
    protected IdentityHubException(ErrorDefinition definition, ErrorCategory category,
                                   String detail, Throwable cause) {
        super(resolveExceptionMessage(definition, category, detail), cause);
        this.definition = definition;
        this.category = category;
        this.detail = detail;
    }

    /** 返回对外稳定错误码。 */
    public String getCode() {
        return definition.code();
    }

    /** 返回失败分类。 */
    public ErrorCategory getCategory() {
        return category;
    }

    /** 返回对外安全文案。 */
    public String getPublicMessage() {
        return definition.resolveMessage(category);
    }

    /** 返回错误定义。 */
    public ErrorDefinition getDefinition() {
        return definition;
    }

    /** 返回仅供日志的诊断细节。 */
    public String getDetail() {
        return detail;
    }

    /** 校验必填参数并生成异常自身的诊断消息。 */
    private static String resolveExceptionMessage(ErrorDefinition definition, ErrorCategory category,
                                                  String detail) {
        if (definition == null) {
            throw new IllegalArgumentException("definition is required");
        }
        if (category == null) {
            throw new IllegalArgumentException("category is required");
        }
        if (detail != null && !detail.isBlank()) {
            return detail;
        }
        return definition.resolveMessage(category);
    }
}
