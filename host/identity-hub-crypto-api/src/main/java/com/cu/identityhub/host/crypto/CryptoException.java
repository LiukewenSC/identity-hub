package com.cu.identityhub.host.crypto;

import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.core.exception.ErrorDefinition;
import com.cu.identityhub.core.exception.IdentityHubException;

/**
 * 统一加密异常：携带归一化错误定义与固定安全 detail，不暴露密钥、明文或完整密文。
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class CryptoException extends IdentityHubException {

    /**
     * 使用归一化错误定义与固定安全 detail 构造异常。
     *
     * @param definition 稳定错误定义
     * @param detail     安全诊断文案；不得包含密钥、明文或密文
     */
    public CryptoException(ErrorDefinition definition, String detail) {
        super(definition, ErrorCategory.BUSINESS, detail);
    }
}
