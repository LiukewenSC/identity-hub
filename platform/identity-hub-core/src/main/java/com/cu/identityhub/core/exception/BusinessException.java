package com.cu.identityhub.core.exception;

import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.core.exception.ErrorDefinition;
import com.cu.identityhub.core.exception.IdentityHubException;

/**
 * 普通业务异常：携带稳定错误定义与可选诊断消息，由 GlobalExceptionHandler 统一转换为 API 响应。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class BusinessException extends IdentityHubException {

    /**
     * 使用错误定义构造业务异常（400）。
     *
     * @param definition 稳定错误定义
     */
    public BusinessException(ErrorDefinition definition) {
        super(definition, ErrorCategory.BUSINESS);
    }

    /**
     * 使用错误定义与诊断消息构造业务异常（400）。
     *
     * @param definition 稳定错误定义
     * @param detail     诊断消息
     */
    public BusinessException(ErrorDefinition definition, String detail) {
        super(definition, ErrorCategory.BUSINESS, detail);
    }

    /**
     * 使用错误定义、失败分类与诊断消息构造业务异常。
     *
     * @param definition 稳定错误定义
     * @param category   失败分类
     * @param detail     诊断消息
     */
    public BusinessException(ErrorDefinition definition, ErrorCategory category, String detail) {
        super(definition, category, detail);
    }
}
