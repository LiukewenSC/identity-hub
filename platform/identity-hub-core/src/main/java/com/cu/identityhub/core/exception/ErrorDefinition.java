package com.cu.identityhub.core.exception;

import java.util.regex.Pattern;

/**
 * 稳定错误定义：只承载对外错误码与安全默认文案。
 * 失败分类由抛出方的异常类型或异常工厂决定，使同一错误码可以在管理、认证等不同场景复用。
 *
 * @param code    对外稳定错误码，进入 ApiResult.code
 * @param message 安全默认文案；为空时回退到失败分类的默认文案
 * @author kewen
 * @since 2026-12-09
 */
public record ErrorDefinition(String code, String message) {

    /** 错误码格式：字母开头，仅允许字母、数字与下划线。 */
    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Za-z][A-Za-z0-9_]*$");

    /**
     * 校验错误码格式并规范化文案空白。
     *
     * @throws IllegalArgumentException 错误码为空或格式非法时抛出
     */
    public ErrorDefinition {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("code is required");
        }
        if (!CODE_PATTERN.matcher(code).matches()) {
            throw new IllegalArgumentException("code format is invalid");
        }
        message = message == null ? null : message.trim();
    }

    /**
     * 解析对外安全文案。
     *
     * @param category 失败分类
     * @return 专属文案或分类默认文案
     */
    public String resolveMessage(ErrorCategory category) {
        if (message != null && !message.isBlank()) {
            return message;
        }
        return category.defaultMessage();
    }
}
