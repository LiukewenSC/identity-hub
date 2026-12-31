package com.cu.identityhub.core.exception;

import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.core.exception.ErrorDefinition;
import com.cu.identityhub.core.exception.IdentityHubException;

/**
 * 权限或安全校验异常：由过滤器或管理接口抛出，统一映射为 HTTP 403。
 *
 * @author kewen
 * @since 2026-12-09
 */
public class AuthorizationException extends IdentityHubException {

    /**
     * 使用错误定义构造权限异常（403）。
     *
     * @param definition 稳定错误定义
     */
    public AuthorizationException(ErrorDefinition definition) {
        super(definition, ErrorCategory.AUTHORIZATION);
    }

    /**
     * 使用错误定义与诊断消息构造权限异常（403）。
     *
     * @param definition 稳定错误定义
     * @param detail     诊断消息
     */
    public AuthorizationException(ErrorDefinition definition, String detail) {
        super(definition, ErrorCategory.AUTHORIZATION, detail);
    }
}
