package com.cu.identityhub.host.userdirectory;

import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.core.exception.ErrorDefinition;
import com.cu.identityhub.core.exception.IdentityHubException;

/**
 * 用户目录管理异常：携带稳定错误定义和字段名，由宿主统一转换为管理 API 错误。
 *
 * @author kewen
 * @since 2026-12-08
 */
public final class UserDirectoryException extends IdentityHubException {

    /** 出错字段；非字段级错误时为 null。 */
    private final String field;

    /**
     * 使用错误定义、字段名与诊断消息构造异常。
     *
     * @param definition 稳定错误定义
     * @param field      出错字段
     * @param message    诊断消息
     */
    public UserDirectoryException(ErrorDefinition definition, String field, String message) {
        super(definition, ErrorCategory.BUSINESS, message);
        this.field = field;
    }

    /** 返回出错字段；非字段级错误时返回 null。 */
    public String getField() {
        return field;
    }
}
