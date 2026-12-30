package com.cu.identityhub.host.crypto.internal;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import com.cu.identityhub.host.crypto.EncryptionService;
import com.cu.identityhub.host.crypto.internal.algorithm.symmetric.SymmetricAlgorithmProvider;
import com.cu.identityhub.host.crypto.internal.algorithm.symmetric.SymmetricAlgorithmRegistry;

import java.nio.charset.StandardCharsets;

/**
 * 默认文本加解密服务：协调密钥环与算法注册表，产物为带算法与密钥版本的自描述信封。
 *
 * <p>加密始终使用逻辑密钥的 active 版本；解密按信封中的 keyName、algorithm 与 keyId
 * 严格匹配配置与密钥，信封头作为 AAD 参与认证。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class DefaultEncryptionService implements EncryptionService {

    /** 密钥环。 */
    private final CryptoKeyRing keyRing;

    /** 算法注册表。 */
    private final SymmetricAlgorithmRegistry algorithmRegistry;

    /**
     * 创建文本加解密服务。
     *
     * @param keyRing           密钥环
     * @param algorithmRegistry 算法注册表
     */
    DefaultEncryptionService(CryptoKeyRing keyRing, SymmetricAlgorithmRegistry algorithmRegistry) {
        this.keyRing = keyRing;
        this.algorithmRegistry = algorithmRegistry;
    }

    @Override
    public String encryptText(String keyName, String plaintext) {
        if (plaintext == null || plaintext.isEmpty()) {
            throw new CryptoException(CryptoErrors.ENCRYPT_FAILED, "plaintext must not be empty");
        }
        CryptoKeyRing.KeyMaterial key = keyRing.activeKey(keyName);
        SymmetricAlgorithmProvider provider = algorithmRegistry.require(key.algorithm());
        String header = EnvelopeCodec.header(key.algorithm(), key.keyName(), key.keyId());
        byte[] payload = provider.encrypt(key.material(), plaintext.getBytes(StandardCharsets.UTF_8),
                header.getBytes(StandardCharsets.UTF_8));
        return EnvelopeCodec.encode(key.algorithm(), key.keyName(), key.keyId(), payload);
    }

    @Override
    public String decryptText(String keyName, String ciphertext) {
        EnvelopeCodec.ParsedEnvelope envelope = EnvelopeCodec.decode(ciphertext);
        if (keyName == null || !keyName.equals(envelope.keyName())) {
            throw new CryptoException(CryptoErrors.ENVELOPE_INVALID, "envelope key name does not match");
        }
        CryptoKeyRing.KeyMaterial key = keyRing.decryptKey(keyName, envelope.keyId(), envelope.algorithm());
        SymmetricAlgorithmProvider provider = algorithmRegistry.require(key.algorithm());
        byte[] plaintext = provider.decrypt(key.material(), envelope.payload(), envelope.aad());
        return new String(plaintext, StandardCharsets.UTF_8);
    }
}
