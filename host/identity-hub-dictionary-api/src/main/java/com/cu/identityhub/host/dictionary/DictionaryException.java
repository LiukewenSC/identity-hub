package com.cu.identityhub.host.dictionary;

import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.core.exception.ErrorDefinition;
import com.cu.identityhub.core.exception.IdentityHubException;

/**
 * 数据字典业务异常：携带稳定错误定义、字段名和仅用于诊断的详情，由宿主统一转换为管理 API 错误。
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class DictionaryException extends IdentityHubException {

    /** 出错字段；非字段级错误时为 null。 */
    private final String field;

    /**
     * 使用错误定义、字段名与诊断消息构造异常。
     *
     * @param definition 稳定错误定义
     * @param field      出错字段
     * @param message    诊断消息
     */
    public DictionaryException(ErrorDefinition definition, String field, String message) {
        super(definition, ErrorCategory.BUSINESS, message);
        this.field = field;
    }

    /**
     * 返回出错字段；非字段级错误返回 null。
     *
     * @return 出错字段名
     */
    public String getField() {
        return field;
    }
}
