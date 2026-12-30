package com.cu.identityhub.host.crypto.internal.asymmetric;

import com.cu.identityhub.host.crypto.AsymmetricEncryptionService;
import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import com.cu.identityhub.host.crypto.internal.asymmetric.algorithm.AsymmetricAlgorithmProvider;
import com.cu.identityhub.host.crypto.internal.asymmetric.algorithm.AsymmetricAlgorithmRegistry;

import java.nio.charset.StandardCharsets;

/**
 * 默认非对称文本加解密服务：协调非对称密钥环与算法注册表，产物为带算法与密钥版本的自描述信封。
 *
 * <p>加密始终使用逻辑密钥的 active 版本公钥；解密按信封中的 keyName、algorithm 与 keyId
 * 严格匹配配置与密钥对，信封头作为算法绑定的上下文。本服务只做纯公钥块加解密，
 * 不包含混合加密、签名/验签或 KEM。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class DefaultAsymmetricEncryptionService implements AsymmetricEncryptionService {

    /** 非对称密钥环。 */
    private final AsymmetricKeyRing keyRing;

    /** 非对称算法注册表。 */
    private final AsymmetricAlgorithmRegistry algorithmRegistry;

    /**
     * 创建非对称文本加解密服务。
     *
     * @param keyRing           非对称密钥环
     * @param algorithmRegistry 非对称算法注册表
     */
    public DefaultAsymmetricEncryptionService(AsymmetricKeyRing keyRing,
                                              AsymmetricAlgorithmRegistry algorithmRegistry) {
        this.keyRing = keyRing;
        this.algorithmRegistry = algorithmRegistry;
    }

    @Override
    public String encryptText(String keyName, String plaintext) {
        if (plaintext == null || plaintext.isEmpty()) {
            throw new CryptoException(CryptoErrors.ENCRYPT_FAILED, "plaintext must not be empty");
        }
        AsymmetricKeyRing.ResolvedKey key = keyRing.activeKey(keyName);
        AsymmetricAlgorithmProvider provider = algorithmRegistry.require(key.algorithm());
        String header = AsymmetricEnvelopeCodec.header(key.algorithm(), key.keyName(), key.keyId());
        byte[] payload = provider.encrypt(key.keyPair(), plaintext.getBytes(StandardCharsets.UTF_8),
                header.getBytes(StandardCharsets.UTF_8));
        return AsymmetricEnvelopeCodec.encode(key.algorithm(), key.keyName(), key.keyId(), payload);
    }

    @Override
    public String decryptText(String keyName, String ciphertext) {
        AsymmetricEnvelopeCodec.ParsedEnvelope envelope = AsymmetricEnvelopeCodec.decode(ciphertext);
        if (keyName == null || !keyName.equals(envelope.keyName())) {
            throw new CryptoException(CryptoErrors.ENVELOPE_INVALID, "envelope key name does not match");
        }
        AsymmetricKeyRing.ResolvedKey key = keyRing.decryptKey(keyName, envelope.keyId(), envelope.algorithm());
        AsymmetricAlgorithmProvider provider = algorithmRegistry.require(key.algorithm());
        byte[] plaintext = provider.decrypt(key.keyPair(), envelope.payload(), envelope.aad());
        return new String(plaintext, StandardCharsets.UTF_8);
    }
}
