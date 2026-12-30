package com.cu.identityhub.host.crypto.internal.symmetric;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import com.cu.identityhub.host.crypto.SymmetricEncryptionService;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.SymmetricAlgorithmProvider;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.SymmetricAlgorithmRegistry;

import java.nio.charset.StandardCharsets;

/**
 * 默认对称文本加解密服务：协调对称密钥环与算法注册表，产物为带算法与密钥版本的自描述信封。
 *
 * <p>加密始终使用逻辑密钥的 active 版本；解密按信封中的 keyName、algorithm 与 keyId
 * 严格匹配配置与密钥，信封头作为 AAD 参与认证。非对称加解密由独立服务与密钥模型承担。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class DefaultSymmetricEncryptionService implements SymmetricEncryptionService {

    /** 对称密钥环。 */
    private final SymmetricKeyRing keyRing;

    /** 对称算法注册表。 */
    private final SymmetricAlgorithmRegistry algorithmRegistry;

    /**
     * 创建对称文本加解密服务。
     *
     * @param keyRing           对称密钥环
     * @param algorithmRegistry 对称算法注册表
     */
    public DefaultSymmetricEncryptionService(SymmetricKeyRing keyRing,
                                             SymmetricAlgorithmRegistry algorithmRegistry) {
        this.keyRing = keyRing;
        this.algorithmRegistry = algorithmRegistry;
    }

    @Override
    public String encryptText(String keyName, String plaintext) {
        if (plaintext == null || plaintext.isEmpty()) {
            throw new CryptoException(CryptoErrors.ENCRYPT_FAILED, "plaintext must not be empty");
        }
        SymmetricKeyRing.KeyMaterial key = keyRing.activeKey(keyName);
        SymmetricAlgorithmProvider provider = algorithmRegistry.require(key.algorithm());
        String header = SymmetricEnvelopeCodec.header(key.algorithm(), key.keyName(), key.keyId());
        byte[] payload = provider.encrypt(key.material(), plaintext.getBytes(StandardCharsets.UTF_8),
                header.getBytes(StandardCharsets.UTF_8));
        return SymmetricEnvelopeCodec.encode(key.algorithm(), key.keyName(), key.keyId(), payload);
    }

    @Override
    public String decryptText(String keyName, String ciphertext) {
        SymmetricEnvelopeCodec.ParsedEnvelope envelope = SymmetricEnvelopeCodec.decode(ciphertext);
        if (keyName == null || !keyName.equals(envelope.keyName())) {
            throw new CryptoException(CryptoErrors.ENVELOPE_INVALID, "envelope key name does not match");
        }
        SymmetricKeyRing.KeyMaterial key = keyRing.decryptKey(keyName, envelope.keyId(), envelope.algorithm());
        SymmetricAlgorithmProvider provider = algorithmRegistry.require(key.algorithm());
        byte[] plaintext = provider.decrypt(key.material(), envelope.payload(), envelope.aad());
        return new String(plaintext, StandardCharsets.UTF_8);
    }
}
