package com.cu.identityhub.kernel.authentication.api.dto;

/**
 * 统一凭据提交的请求：一次认证轨迹只能提交一份凭据，
 * 凭据类型与字段解释由插件完成，credential 允许为空。
 *
 * @param traceId     认证轨迹 ID
 * @param credential  渠道无关的认证凭据
 * @author kewen
 * @since 2026-12-07
 */
public record AuthenticateReq(String traceId, CredentialReq credential) {
}
