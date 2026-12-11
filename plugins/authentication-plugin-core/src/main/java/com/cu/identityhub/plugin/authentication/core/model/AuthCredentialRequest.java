package com.cu.identityhub.plugin.authentication.core.model;

/**
 * 统一凭据认证请求：轨迹 ID、当前实例视图与渠道无关凭据。
 * 插件通过类型与字段解释凭据，具体字段语义由插件定义。
 *
 * @param traceId                         认证轨迹 ID
 * @param authenticationPluginInstanceView 当前认证实例视图
 * @param credential                      渠道无关凭据；为空按拒绝处理
 * @author kewen
 * @since 2026-12-07
 */
public record AuthCredentialRequest(
        String traceId,
        AuthenticationPluginInstanceView authenticationPluginInstanceView,
        AuthCredential credential) {
}
