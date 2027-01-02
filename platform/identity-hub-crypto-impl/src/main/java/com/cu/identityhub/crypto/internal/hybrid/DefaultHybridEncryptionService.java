package com.cu.identityhub.crypto.internal.hybrid;

import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.crypto.HybridEncryptionService;
import com.cu.identityhub.crypto.internal.asymmetric.AsymmetricKeyRing;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.AsymmetricAlgorithmProvider;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.AsymmetricAlgorithmRegistry;
import com.cu.identityhub.crypto.internal.common.CryptoTokenFormat;
import com.cu.identityhub.crypto.internal.symmetric.algorithm.SymmetricAlgorithmProvider;
import com.cu.identityhub.crypto.internal.symmetric.algorithm.SymmetricAlgorithmRegistry;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 默认混合文本加解密服务：复用非对称密钥对封装一次性 DEK，并复用对称 AEAD provider 加密正文。
 *
 * <p>加密使用非对称逻辑密钥 active 版本公钥与配置的内容算法；解密严格校验调用方 keyName、
 * 按信封 contentAlgorithm 选择已注册对称 provider、按 wrapAlgorithm 与 keyId 使用保留版本私钥解封，
 * 不回退其它算法或 active 版本。信封头与 wrappedDEK 同时作为内容 AEAD 的 AAD，RSA 封装还将信封头
 * 作为 OAEP label；解封出的 DEK 长度必须与内容算法要求一致。DEK 只在单次调用内存在，结束时尽力清零。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class DefaultHybridEncryptionService implements HybridEncryptionService {

    /** 非对称密钥环，复用既有密钥对配置、版本轮转与 required 校验。 */
    private final AsymmetricKeyRing asymmetricKeyRing;

    /** 非对称算法注册表，用于按封装算法取纯块加解密 provider。 */
    private final AsymmetricAlgorithmRegistry asymmetricAlgorithmRegistry;

    /** 对称算法注册表，用于按内容算法取 AEAD provider。 */
    private final SymmetricAlgorithmRegistry symmetricAlgorithmRegistry;

    /** 已校验的显式内容算法配置：仅保存 keyName 到内容算法标识，不保存任何密钥材料。 */
    private final Map<String, String> contentAlgorithms;

    /** 安全随机数生成器，用于为每条密文生成独立的一次性 DEK。 */
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * 创建混合文本加解密服务并校验混合配置结构。
     *
     * @param properties                 混合内容算法配置属性
     * @param asymmetricKeyRing          共享非对称密钥环
     * @param asymmetricAlgorithmRegistry 共享非对称算法注册表
     * @param symmetricAlgorithmRegistry 共享对称算法注册表
     * @throws CryptoException 配置为空、逻辑密钥非法、内容算法未注册或引用未配置的非对称逻辑密钥时抛出
     */
    public DefaultHybridEncryptionService(HybridKeyProperties properties,
                                          AsymmetricKeyRing asymmetricKeyRing,
                                          AsymmetricAlgorithmRegistry asymmetricAlgorithmRegistry,
                                          SymmetricAlgorithmRegistry symmetricAlgorithmRegistry) {
        if (properties == null || asymmetricKeyRing == null
                || asymmetricAlgorithmRegistry == null || symmetricAlgorithmRegistry == null) {
            throw configInvalid("hybrid crypto configuration is incomplete");
        }
        this.asymmetricKeyRing = asymmetricKeyRing;
        this.asymmetricAlgorithmRegistry = asymmetricAlgorithmRegistry;
        this.symmetricAlgorithmRegistry = symmetricAlgorithmRegistry;

        Map<String, String> validated = new LinkedHashMap<>();
        Map<String, HybridKeyProperties.KeyDefinition> configured = properties.getKeys();
        if (configured != null) {
            for (Map.Entry<String, HybridKeyProperties.KeyDefinition> entry : configured.entrySet()) {
                String keyName = entry.getKey();
                if (!CryptoTokenFormat.isValidToken(keyName)) {
                    throw configInvalid("logical key name is invalid");
                }
                // 混合配置只引用既有非对称逻辑密钥，不复制或新建密钥材料。
                if (!asymmetricKeyRing.hasKey(keyName)) {
                    throw configInvalid("asymmetric logical key is not configured");
                }
                String contentAlgorithm = explicitContentAlgorithm(entry.getValue());
                if (contentAlgorithm == null) {
                    continue;
                }
                if (!CryptoTokenFormat.isValidToken(contentAlgorithm)) {
                    throw configInvalid("content algorithm is invalid");
                }
                // 显式配置的内容算法必须在启动期可被对称注册表解析，非法配置直接阻断启动。
                requireSelectableContentAlgorithm(contentAlgorithm);
                validated.put(keyName, contentAlgorithm);
            }
        }
        this.contentAlgorithms = Map.copyOf(validated);
    }

    @Override
    public String encryptText(String keyName, String plaintext) {
        if (plaintext == null || plaintext.isEmpty()) {
            throw new CryptoException(CryptoErrors.ENCRYPT_FAILED, "plaintext must not be empty");
        }
        AsymmetricKeyRing.ResolvedKey key = asymmetricKeyRing.activeKey(keyName);
        String contentAlgorithm = contentAlgorithms.getOrDefault(
                keyName, HybridKeyProperties.DEFAULT_CONTENT_ALGORITHM);
        SymmetricAlgorithmProvider contentProvider = symmetricAlgorithmRegistry.require(contentAlgorithm);
        AsymmetricAlgorithmProvider wrapProvider = asymmetricAlgorithmRegistry.require(key.algorithm());
        String header = HybridEnvelopeCodec.header(
                key.algorithm(), contentAlgorithm, key.keyName(), key.keyId());
        byte[] headerBytes = header.getBytes(StandardCharsets.UTF_8);

        // DEK 每条密文全新随机且长度按内容算法要求：绝不复用配置里的对称密钥，
        // 否则一条混合密文泄露即波及全部，且轮转不到内容密钥的隔离粒度。
        byte[] dek = new byte[contentProvider.keyLengthBytes()];
        secureRandom.nextBytes(dek);
        try {
            // 信封头同时作 OAEP label：wrappedDEK 与头绑定，DEK 被搬到另一信封头下即解不开。
            byte[] wrappedDek = wrapProvider.encrypt(key.keyPair(), dek, headerBytes);
            if (wrappedDek == null || wrappedDek.length == 0
                    || wrappedDek.length > HybridEnvelopeCodec.MAX_WRAPPED_DEK_LENGTH_BYTES) {
                throw new CryptoException(CryptoErrors.ENCRYPT_FAILED,
                        "wrapped data key length is invalid");
            }
            byte[] contentPayload = contentProvider.encrypt(dek, plaintext.getBytes(StandardCharsets.UTF_8),
                    contentAad(headerBytes, wrappedDek));
            return HybridEnvelopeCodec.encode(key.algorithm(), contentAlgorithm, key.keyName(), key.keyId(),
                    wrappedDek, contentPayload);
        } finally {
            Arrays.fill(dek, (byte) 0);
        }
    }

    @Override
    public String decryptText(String keyName, String ciphertext) {
        HybridEnvelopeCodec.ParsedEnvelope envelope = HybridEnvelopeCodec.decode(ciphertext);
        if (keyName == null || !keyName.equals(envelope.keyName())) {
            throw new CryptoException(CryptoErrors.ENVELOPE_INVALID, "envelope key name does not match");
        }
        // 内容算法以信封自描述为准，便于切换加密配置后旧密文仍可按原算法解密；未知算法失败关闭。
        SymmetricAlgorithmProvider contentProvider = symmetricAlgorithmRegistry.require(
                envelope.contentAlgorithm());
        AsymmetricKeyRing.ResolvedKey key = asymmetricKeyRing.decryptKey(
                keyName, envelope.keyId(), envelope.wrapAlgorithm());
        AsymmetricAlgorithmProvider wrapProvider = asymmetricAlgorithmRegistry.require(key.algorithm());
        byte[] headerBytes = envelope.headerBytes();

        byte[] dek = null;
        try {
            dek = wrapProvider.decrypt(key.keyPair(), envelope.wrappedDek(), headerBytes);
            // DEK 长度必须严格等于内容算法要求，防止异常封装输出被用于其它长度算法或越界。
            if (dek == null || dek.length != contentProvider.keyLengthBytes()) {
                throw new CryptoException(CryptoErrors.DECRYPT_FAILED,
                        "decrypted data key length is invalid");
            }
            byte[] plaintext = contentProvider.decrypt(dek, envelope.symmetricPayload(),
                    contentAad(headerBytes, envelope.wrappedDek()));
            return new String(plaintext, StandardCharsets.UTF_8);
        } finally {
            if (dek != null) {
                Arrays.fill(dek, (byte) 0);
            }
        }
    }

    private String explicitContentAlgorithm(HybridKeyProperties.KeyDefinition definition) {
        if (definition == null || definition.getContentAlgorithm() == null
                || definition.getContentAlgorithm().isBlank()) {
            return null;
        }
        return definition.getContentAlgorithm().trim();
    }

    private void requireSelectableContentAlgorithm(String contentAlgorithm) {
        try {
            symmetricAlgorithmRegistry.require(contentAlgorithm);
        } catch (CryptoException e) {
            throw configInvalid("hybrid content algorithm is not registered");
        }
    }

    private byte[] contentAad(byte[] headerBytes, byte[] wrappedDek) {
        // AAD = 信封头 || wrappedDEK：正文不只绑头，还绑这一次封装的 DEK，
        // 攻击者把另一条密文的 wrappedDEK 拼进本载荷会因认证失败而非解出混合正文。
        byte[] aad = new byte[headerBytes.length + wrappedDek.length];
        System.arraycopy(headerBytes, 0, aad, 0, headerBytes.length);
        System.arraycopy(wrappedDek, 0, aad, headerBytes.length, wrappedDek.length);
        return aad;
    }

    private CryptoException configInvalid(String detail) {
        return new CryptoException(CryptoErrors.CONFIG_INVALID, detail);
    }
}
