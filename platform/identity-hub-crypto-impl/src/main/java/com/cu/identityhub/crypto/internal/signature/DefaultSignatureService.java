package com.cu.identityhub.crypto.internal.signature;

import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.crypto.SignatureService;
import com.cu.identityhub.crypto.internal.signature.algorithm.SignatureAlgorithmProvider;
import com.cu.identityhub.crypto.internal.signature.algorithm.SignatureAlgorithmRegistry;

import java.nio.charset.StandardCharsets;

/**
 * 默认非对称文本签名服务：协调签名密钥环与算法注册表，产物为带算法、逻辑密钥名与密钥版本的
 * 自描述 {@code ihs1} 签名信封。
 *
 * <p>签名始终使用逻辑密钥 active 版本私钥；验签先校验调用方 keyName 与信封一致，再按信封中的
 * keyName、algorithm 与 keyId 严格匹配配置与公钥，不回退 active 或其它版本。签名输入帧由信封头、
 * NUL 分隔字节与原文 UTF-8 字节组成，头部随原文一起被签名绑定。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class DefaultSignatureService implements SignatureService {

    /** 签名密钥环。 */
    private final SignatureKeyRing keyRing;

    /** 签名算法注册表。 */
    private final SignatureAlgorithmRegistry algorithmRegistry;

    /**
     * 创建签名服务。
     *
     * @param keyRing           签名密钥环
     * @param algorithmRegistry 签名算法注册表
     */
    public DefaultSignatureService(SignatureKeyRing keyRing, SignatureAlgorithmRegistry algorithmRegistry) {
        this.keyRing = keyRing;
        this.algorithmRegistry = algorithmRegistry;
    }

    @Override
    public String signText(String keyName, String plaintext) {
        // 空原文拒绝签名，避免产出一帧只含信封头的退化签名在验签侧与真实空载荷混淆。
        if (plaintext == null || plaintext.isEmpty()) {
            throw new CryptoException(CryptoErrors.SIGN_FAILED, "plaintext must not be empty");
        }
        SignatureKeyRing.ResolvedKey key = keyRing.signingKey(keyName);
        SignatureAlgorithmProvider provider = algorithmRegistry.require(key.algorithm());
        String header = SignatureEnvelopeCodec.header(key.algorithm(), key.keyName(), key.keyId());
        byte[] signedBytes = SignatureEnvelopeCodec.signingInput(
                header.getBytes(StandardCharsets.UTF_8), plaintext.getBytes(StandardCharsets.UTF_8));
        byte[] signature = provider.sign(key.material(), signedBytes);
        return SignatureEnvelopeCodec.encode(key.algorithm(), key.keyName(), key.keyId(), signature);
    }

    @Override
    public void verifyText(String keyName, String plaintext, String signature) {
        // 验签侧空原文统一归 SIGNATURE_INVALID 而非 SIGN_FAILED：
        // 调用方只需处理「验签未通过」一种结果，不据此区分空输入与签名不符等可探测细节。
        if (plaintext == null || plaintext.isEmpty()) {
            throw new CryptoException(CryptoErrors.SIGNATURE_INVALID, "signature verification failed");
        }
        SignatureEnvelopeCodec.ParsedEnvelope envelope = SignatureEnvelopeCodec.decode(signature);
        if (keyName == null || !keyName.equals(envelope.keyName())) {
            throw new CryptoException(CryptoErrors.ENVELOPE_INVALID, "envelope key name does not match");
        }
        SignatureKeyRing.ResolvedKey key = keyRing.verifyKey(
                keyName, envelope.keyId(), envelope.algorithm());
        SignatureAlgorithmProvider provider = algorithmRegistry.require(key.algorithm());
        // 验签帧必须用信封自身重建的头，而非当前配置头：密钥轮转后旧版本签名仍按签发帧验签，
        // 若误用 active 头，历史签名会在轮转后集体失效。
        byte[] signedBytes = envelope.signingInput(plaintext);
        provider.verify(key.material(), signedBytes, envelope.signature());
    }
}
