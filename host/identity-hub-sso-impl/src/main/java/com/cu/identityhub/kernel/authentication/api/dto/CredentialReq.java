package com.cu.identityhub.kernel.authentication.api.dto;

import java.util.Map;

/**
 * 统一认证端点的渠道无关凭据：{@code type} 标识凭据类型，
 * {@code values} 承载类型特定的字段（如密码、验证码）。
 *
 * @param type   凭据类型，如 password、verification_code
 * @param values 凭据字段键值对
 * @author kewen
 * @since 2026-12-07
 */
public record CredentialReq(String type, Map<String, String> values) {
}
