package com.cu.identityhub.plugin.authentication.core.model;

import java.util.Objects;

/**
 * 校验验证码阶段的请求对象：携带实例、目标地址与用户提交的验证码。
 * 验证码字段在构造时强制非空，缺失应在统一凭据转换层以契约异常提前拦截。
 *
 * @param authenticationPluginInstanceView 当前认证插件实例及其插件配置
 * @param destination                      验证码目标地址，由具体渠道解释
 * @param code                             用户提交的验证码，必填
 * @author kewen
 * @since 2026-12-07
 */
public record VerifyVerificationCodeRequest(
        AuthenticationPluginInstanceView authenticationPluginInstanceView,
        String destination,
        String code) {

    public VerifyVerificationCodeRequest {
        Objects.requireNonNull(code, "code is required");
    }
}
