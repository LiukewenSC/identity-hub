package com.cu.identityhub.plugin.authentication.core.model;

/**
 * 发送验证码阶段的请求对象：只携带当前认证插件实例与目标地址，不携带验证码。
 *
 * @param authenticationPluginInstanceView 当前认证插件实例及其插件配置
 * @param destination                      验证码目标地址，由具体渠道解释
 * @author kewen
 * @since 2026-12-07
 */
public record SendVerificationCodeRequest(
        AuthenticationPluginInstanceView authenticationPluginInstanceView,
        String destination) {
}
