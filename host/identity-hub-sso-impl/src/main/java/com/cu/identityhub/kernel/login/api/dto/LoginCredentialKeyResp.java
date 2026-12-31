package com.cu.identityhub.kernel.login.api.dto;

/**
 * 登录凭据公钥响应：返回浏览器构造 {@code iha1} 信封所需的 active 公钥元数据与 SPKI 公钥，
 * 不包含私钥材料。
 *
 * @param keyName   逻辑密钥名
 * @param keyId     active 密钥版本标识
 * @param algorithm 算法标识
 * @param publicKey X.509 SubjectPublicKeyInfo DER 的 Base64 公钥
 * @author kewen
 * @since 2026-12-31
 */
public record LoginCredentialKeyResp(String keyName, String keyId, String algorithm, String publicKey) {
}
