package com.cu.identityhub.crypto;

/**
 * 非对称逻辑密钥 active 版本的公钥导出视图：承载逻辑密钥名、密钥版本、算法标识与
 * X.509 SubjectPublicKeyInfo DER 的 Base64 公钥，不包含任何私钥材料。
 *
 * @param keyName   逻辑密钥名
 * @param keyId     active 密钥版本标识
 * @param algorithm 算法标识
 * @param publicKey X.509 SubjectPublicKeyInfo DER 的 Base64 公钥文本
 * @author kewen
 * @since 2026-12-31
 */
public record ActivePublicKey(String keyName, String keyId, String algorithm, String publicKey) {
}
