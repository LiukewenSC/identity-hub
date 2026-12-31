package com.cu.identityhub.host.crypto;

import com.cu.identityhub.core.exception.ErrorDefinition;

/**
 * 统一加密场景的稳定错误定义；错误码只表达归一化失败类别，不包含密钥、明文或密文。
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class CryptoErrors {

    /** 逻辑密钥、active 版本或信封引用的密钥版本不可用。 */
    public static final ErrorDefinition KEY_UNAVAILABLE =
            new ErrorDefinition("CRYPTO_KEY_UNAVAILABLE", "Encryption key is unavailable");
    /** 密钥材料格式非法或长度不符合算法要求。 */
    public static final ErrorDefinition KEY_INVALID =
            new ErrorDefinition("CRYPTO_KEY_INVALID", "Encryption key is invalid");
    /** 算法标识未注册、与密钥声明不一致或信封算法不被支持。 */
    public static final ErrorDefinition ALGORITHM_UNSUPPORTED =
            new ErrorDefinition("CRYPTO_ALGORITHM_UNSUPPORTED", "Encryption algorithm is not supported");
    /** 信封格式、版本、字段或载荷编码非法。 */
    public static final ErrorDefinition ENVELOPE_INVALID =
            new ErrorDefinition("CRYPTO_ENVELOPE_INVALID", "Ciphertext envelope is invalid");
    /** 密钥环或算法注册配置非法。 */
    public static final ErrorDefinition CONFIG_INVALID =
            new ErrorDefinition("CRYPTO_CONFIG_INVALID", "Encryption configuration is invalid");
    /** 加密操作失败。 */
    public static final ErrorDefinition ENCRYPT_FAILED =
            new ErrorDefinition("CRYPTO_ENCRYPT_FAILED", "Encryption operation failed");
    /** 解密认证失败或密文不可解密。 */
    public static final ErrorDefinition DECRYPT_FAILED =
            new ErrorDefinition("CRYPTO_DECRYPT_FAILED", "Ciphertext decryption failed");
    /** 签名操作失败。 */
    public static final ErrorDefinition SIGN_FAILED =
            new ErrorDefinition("CRYPTO_SIGN_FAILED", "Signature operation failed");
    /** 验签失败：签名无效、格式非法或验签运算失败。 */
    public static final ErrorDefinition SIGNATURE_INVALID =
            new ErrorDefinition("CRYPTO_SIGNATURE_INVALID", "Signature is invalid");

    private CryptoErrors() {
    }
}
