package com.cu.identityhub.plugin.authentication.core.exception;

import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.core.exception.ErrorDefinition;
import com.cu.identityhub.core.exception.IdentityHubException;

/**
 * 认证插件契约异常：统一承载认证失败、请求非法、配置非法与渠道失败。
 * 失败分类由工厂方法决定，插件只提供稳定错误定义；宿主按分类返回统一 ApiResult。
 *
 * @author kewen
 * @since 2026-12-09
 */
public class AuthenticationException extends IdentityHubException {

    /**
     * 构造认证失败异常（401）。
     *
     * @param definition 稳定错误定义
     */
    public AuthenticationException(ErrorDefinition definition) {
        super(definition, ErrorCategory.AUTHENTICATION);
    }

    /**
     * 构造认证失败异常（401），附带仅供日志的诊断细节。
     *
     * @param definition 稳定错误定义
     * @param detail     仅供日志的诊断细节
     */
    public AuthenticationException(ErrorDefinition definition, String detail) {
        super(definition, ErrorCategory.AUTHENTICATION, detail);
    }

    private AuthenticationException(ErrorDefinition definition, ErrorCategory category, String detail) {
        super(definition, category, detail);
    }

    /**
     * 构造认证失败异常（401）。
     *
     * @param definition 稳定错误定义
     * @return 认证失败异常
     */
    public static AuthenticationException failed(ErrorDefinition definition) {
        return new AuthenticationException(definition);
    }

    /**
     * 构造认证失败异常（401），附带诊断细节。
     *
     * @param definition 稳定错误定义
     * @param detail     仅供日志的诊断细节
     * @return 认证失败异常
     */
    public static AuthenticationException failed(ErrorDefinition definition, String detail) {
        return new AuthenticationException(definition, detail);
    }

    /**
     * 构造请求非法异常（400）。
     *
     * @param definition 稳定错误定义
     * @return 请求非法异常
     */
    public static AuthenticationException invalidRequest(ErrorDefinition definition) {
        return new AuthenticationException(definition, ErrorCategory.USAGE, null);
    }

    /**
     * 构造请求非法异常（400），附带诊断细节。
     *
     * @param definition 稳定错误定义
     * @param detail     仅供日志的诊断细节
     * @return 请求非法异常
     */
    public static AuthenticationException invalidRequest(ErrorDefinition definition, String detail) {
        return new AuthenticationException(definition, ErrorCategory.USAGE, detail);
    }

    /**
     * 构造配置非法异常（500）。
     *
     * @param definition 稳定错误定义
     * @return 配置非法异常
     */
    public static AuthenticationException config(ErrorDefinition definition) {
        return new AuthenticationException(definition, ErrorCategory.SYSTEM, null);
    }

    /**
     * 构造配置非法异常（500），附带诊断细节。
     *
     * @param definition 稳定错误定义
     * @param detail     仅供日志的诊断细节
     * @return 配置非法异常
     */
    public static AuthenticationException config(ErrorDefinition definition, String detail) {
        return new AuthenticationException(definition, ErrorCategory.SYSTEM, detail);
    }

    /**
     * 构造渠道失败异常（500）。
     *
     * @param definition 稳定错误定义
     * @return 渠道失败异常
     */
    public static AuthenticationException channelFailure(ErrorDefinition definition) {
        return new AuthenticationException(definition, ErrorCategory.SYSTEM, null);
    }

    /**
     * 构造渠道失败异常（500），附带诊断细节。
     *
     * @param definition 稳定错误定义
     * @param detail     仅供日志的诊断细节
     * @return 渠道失败异常
     */
    public static AuthenticationException channelFailure(ErrorDefinition definition, String detail) {
        return new AuthenticationException(definition, ErrorCategory.SYSTEM, detail);
    }
}
