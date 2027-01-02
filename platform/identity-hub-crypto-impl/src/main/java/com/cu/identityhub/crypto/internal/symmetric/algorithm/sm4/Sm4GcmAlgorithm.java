package com.cu.identityhub.crypto.internal.symmetric.algorithm.sm4;

import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.crypto.internal.symmetric.SymmetricEnvelopeCodec;
import com.cu.identityhub.crypto.internal.symmetric.algorithm.SymmetricAlgorithmProvider;
import org.bouncycastle.crypto.InvalidCipherTextException;
import org.bouncycastle.crypto.engines.SM4Engine;
import org.bouncycastle.crypto.modes.GCMBlockCipher;
import org.bouncycastle.crypto.params.AEADParameters;
import org.bouncycastle.crypto.params.KeyParameter;

import java.security.SecureRandom;
import java.util.Arrays;

/**
 * 国密 SM4-GCM 对称认证加密实现：使用 BouncyCastle 轻量 API（{@link SM4Engine} +
 * {@link GCMBlockCipher}），16 字节密钥、每次加密独立生成 12 字节随机 IV 与 128 位认证标签，
 * 载荷布局为 {@code IV || ciphertext || tag}，信封头作为 AAD 参与认证。
 *
 * <p>采用轻量 API 并每次调用创建独立对象，不注册全局 JCA provider，也不依赖容器内
 * provider 顺序；加解密失败统一转换为固定安全文案的加密异常，不泄露密钥、明文或密文。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class Sm4GcmAlgorithm implements SymmetricAlgorithmProvider {

    /** 信封与密钥环使用的算法标识。 */
    public static final String ALGORITHM_ID = "SM4_GCM";

    /** SM4 密钥长度（字节）。 */
    private static final int KEY_LENGTH_BYTES = 16;

    /** GCM 认证标签长度（位）。 */
    private static final int TAG_LENGTH_BITS = 128;

    /** 安全随机数生成器。 */
    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    public String algorithmId() {
        return ALGORITHM_ID;
    }

    @Override
    public int keyLengthBytes() {
        return KEY_LENGTH_BYTES;
    }

    @Override
    public byte[] encrypt(byte[] keyMaterial, byte[] plaintext, byte[] aad) {
        validateKey(keyMaterial);
        byte[] iv = new byte[SymmetricEnvelopeCodec.IV_LENGTH_BYTES];
        secureRandom.nextBytes(iv);
        try {
            // 每次调用新建轻量 cipher 对象：BC 对象非线程安全且不注册全局 JCA provider，避免污染宿主加密栈。
            GCMBlockCipher cipher = new GCMBlockCipher(new SM4Engine());
            cipher.init(true, new AEADParameters(new KeyParameter(keyMaterial), TAG_LENGTH_BITS, iv, aadOrEmpty(aad)));
            byte[] encrypted = new byte[cipher.getOutputSize(plaintext.length)];
            int length = cipher.processBytes(plaintext, 0, plaintext.length, encrypted, 0);
            length += cipher.doFinal(encrypted, length);
            // doFinal 尾部即 128 位标签，与 IV 一并前置自描述，解密侧无需另行保存 nonce。
            byte[] payload = new byte[iv.length + length];
            System.arraycopy(iv, 0, payload, 0, iv.length);
            System.arraycopy(encrypted, 0, payload, iv.length, length);
            return payload;
        } catch (InvalidCipherTextException | RuntimeException e) {
            throw new CryptoException(CryptoErrors.ENCRYPT_FAILED, "encryption operation failed");
        }
    }

    @Override
    public byte[] decrypt(byte[] keyMaterial, byte[] payload, byte[] aad) {
        validateKey(keyMaterial);
        if (payload == null
                || payload.length < SymmetricEnvelopeCodec.IV_LENGTH_BYTES + SymmetricEnvelopeCodec.TAG_LENGTH_BYTES) {
            throw new CryptoException(CryptoErrors.ENVELOPE_INVALID, "payload is too short");
        }
        try {
            byte[] iv = Arrays.copyOfRange(payload, 0, SymmetricEnvelopeCodec.IV_LENGTH_BYTES);
            GCMBlockCipher cipher = new GCMBlockCipher(new SM4Engine());
            cipher.init(false, new AEADParameters(new KeyParameter(keyMaterial), TAG_LENGTH_BITS, iv, aadOrEmpty(aad)));
            int ciphertextLength = payload.length - SymmetricEnvelopeCodec.IV_LENGTH_BYTES;
            byte[] plaintext = new byte[cipher.getOutputSize(ciphertextLength)];
            int length = cipher.processBytes(payload, SymmetricEnvelopeCodec.IV_LENGTH_BYTES,
                    ciphertextLength, plaintext, 0);
            length += cipher.doFinal(plaintext, length);
            // getOutputSize 是上界预分配，实际明文可能更短，须按 doFinal 返回的真实长度裁剪再返回。
            return length == plaintext.length ? plaintext : Arrays.copyOf(plaintext, length);
        } catch (InvalidCipherTextException | RuntimeException e) {
            throw new CryptoException(CryptoErrors.DECRYPT_FAILED, "ciphertext authentication failed");
        }
    }

    private byte[] aadOrEmpty(byte[] aad) {
        // BC 的 AEADParameters 不接受 null AAD；空数组与「无附加认证数据」语义等价，故在此归一。
        return aad == null ? new byte[0] : aad;
    }

    private void validateKey(byte[] keyMaterial) {
        if (keyMaterial == null || keyMaterial.length != KEY_LENGTH_BYTES) {
            throw new CryptoException(CryptoErrors.KEY_INVALID, "key material must be 16 bytes");
        }
    }
}
