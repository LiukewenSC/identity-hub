package com.cu.identityhub.kernel.login.error;

import com.cu.identityhub.core.exception.ErrorDefinition;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;

/**
 * 登录态参数解析异常：由 LoginStateResolver 在加载与校验 {@code @LoginStateParam}
 * 时抛出，由 GlobalExceptionHandler 按认证失败统一处理。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class LoginStateException extends AuthenticationException {

    /**
     * 使用错误定义构造登录态异常（401）。
     *
     * @param definition 稳定错误定义
     */
    public LoginStateException(ErrorDefinition definition) {
        super(definition);
    }

    /**
     * 使用错误定义与诊断消息构造登录态异常（401）。
     *
     * @param definition 稳定错误定义
     * @param detail     诊断消息
     */
    public LoginStateException(ErrorDefinition definition, String detail) {
        super(definition, detail);
    }
}
