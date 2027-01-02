package com.cu.identityhub.crypto.internal.asymmetric.algorithm.rsa;

import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.AsymmetricAlgorithmProvider;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.AsymmetricKeyPair;

import javax.crypto.Cipher;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;

/**
 * RSA-OAEP-SHA256 非对称公钥块加解密实现：基于 JDK 原生 JCA，密钥至少 2048 位，
 * OAEP 摘要与 MGF1 均使用 SHA-256，信封头字节作为 OAEP label 参与完整性绑定。
 *
 * <p>明文长度受 RSA 模长限制（{@code k - 2 * 32 - 2}，2048 位密钥上限 190 字节），
 * 超限直接失败而不截断；每次加密的随机性由 JCA OAEP 实现提供。失败统一转换为固定安全文案的
 * 加密异常，不泄露密钥、明文或密文，也不引入后量子、签名或混合加密语义。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class RsaOaepSha256Algorithm implements AsymmetricAlgorithmProvider {

    /** 信封与密钥环使用的算法标识。 */
    public static final String ALGORITHM_ID = "RSA_OAEP_SHA256";

    /** RSA 最小密钥位数。 */
    private static final int MIN_KEY_BITS = 2048;

    /** OAEP 摘要长度（字节）：SHA-256 为 32 字节。 */
    private static final int HASH_LENGTH_BYTES = 32;

    /** JCA RSA-OAEP 变换名。 */
    private static final String TRANSFORMATION = "RSA/ECB/OAEPPadding";

    /** OAEP 摘要算法名。 */
    private static final String OAEP_DIGEST = "SHA-256";

    /** MGF1 摘要算法名。 */
    private static final String MGF1_DIGEST = "SHA-256";

    /** 密钥算法名。 */
    private static final String KEY_ALGORITHM = "RSA";

    @Override
    public String algorithmId() {
        return ALGORITHM_ID;
    }

    @Override
    public AsymmetricKeyPair parseKeyPair(byte[] privateKeyDer, byte[] publicKeyDer) {
        if (privateKeyDer == null || privateKeyDer.length == 0
                || publicKeyDer == null || publicKeyDer.length == 0) {
            throw keyInvalid("key material is incomplete");
        }
        PrivateKey privateKey;
        PublicKey publicKey;
        try {
            KeyFactory keyFactory = KeyFactory.getInstance(KEY_ALGORITHM);
            privateKey = keyFactory.generatePrivate(new PKCS8EncodedKeySpec(privateKeyDer));
            publicKey = keyFactory.generatePublic(new X509EncodedKeySpec(publicKeyDer));
        } catch (GeneralSecurityException | RuntimeException e) {
            throw keyInvalid("key material is invalid");
        }
        if (!(privateKey instanceof RSAPrivateCrtKey rsaPrivate) || !(publicKey instanceof RSAPublicKey rsaPublic)) {
            throw keyInvalid("key material is invalid");
        }
        if (rsaPrivate.getModulus().bitLength() < MIN_KEY_BITS || rsaPublic.getModulus().bitLength() < MIN_KEY_BITS) {
            throw keyInvalid("RSA key size is too small");
        }
        // 公私钥必须同模数且同公钥指数，否则解密必然失败且说明配置材料配错。
        if (!rsaPrivate.getModulus().equals(rsaPublic.getModulus())
                || !rsaPrivate.getPublicExponent().equals(rsaPublic.getPublicExponent())) {
            throw keyInvalid("key pair does not match");
        }
        return new RsaKeyPair(rsaPrivate, rsaPublic);
    }

    @Override
    public byte[] encrypt(AsymmetricKeyPair keyPair, byte[] plaintext, byte[] headerBytes) {
        RsaKeyPair rsaKeyPair = requireKeyPair(keyPair);
        if (plaintext == null || plaintext.length == 0) {
            throw new CryptoException(CryptoErrors.ENCRYPT_FAILED, "plaintext must not be empty");
        }
        int maxPlaintextBytes = maxPlaintextBytes(rsaKeyPair.publicKey());
        if (plaintext.length > maxPlaintextBytes) {
            // RSA-OAEP 单块容量有限，超限必须拒绝，不能截断或悄悄切换为混合加密。
            throw new CryptoException(CryptoErrors.ENCRYPT_FAILED, "plaintext is too long for RSA-OAEP");
        }
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, rsaKeyPair.publicKey(), oaepSpec(headerBytes));
            return cipher.doFinal(plaintext);
        } catch (GeneralSecurityException | RuntimeException e) {
            throw new CryptoException(CryptoErrors.ENCRYPT_FAILED, "encryption operation failed");
        }
    }

    @Override
    public byte[] decrypt(AsymmetricKeyPair keyPair, byte[] ciphertext, byte[] headerBytes) {
        RsaKeyPair rsaKeyPair = requireKeyPair(keyPair);
        int modulusBytes = (rsaKeyPair.privateKey().getModulus().bitLength() + 7) / 8;
        // RSA 密文恒为模长字节：长度不对必是截断/拼接错的块，先在此统一失败，
        // 不把长度问题留给各 JCA 实现给出不一致的解密异常。
        if (ciphertext == null || ciphertext.length != modulusBytes) {
            throw new CryptoException(CryptoErrors.DECRYPT_FAILED, "ciphertext decryption failed");
        }
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, rsaKeyPair.privateKey(), oaepSpec(headerBytes));
            return cipher.doFinal(ciphertext);
        } catch (GeneralSecurityException | RuntimeException e) {
            throw new CryptoException(CryptoErrors.DECRYPT_FAILED, "ciphertext decryption failed");
        }
    }

    private RsaKeyPair requireKeyPair(AsymmetricKeyPair keyPair) {
        if (!(keyPair instanceof RsaKeyPair rsaKeyPair)) {
            throw keyInvalid("key material is invalid");
        }
        return rsaKeyPair;
    }

    private OAEPParameterSpec oaepSpec(byte[] headerBytes) {
        // 服务层恒传信封头作 label；null 仅出现在 provider 直调场景，归一为空 label 与传输层「无绑定」等价。
        byte[] label = headerBytes == null ? new byte[0] : headerBytes;
        return new OAEPParameterSpec(OAEP_DIGEST, "MGF1",
                new MGF1ParameterSpec(MGF1_DIGEST), new PSource.PSpecified(label));
    }

    private int maxPlaintextBytes(RSAPublicKey publicKey) {
        // OAEP 单块容量公式 k - 2*hLen - 2：减去两份 SHA-256 摘要掩码与填充长度字节，2048 位密钥即 190 字节。
        int modulusBytes = (publicKey.getModulus().bitLength() + 7) / 8;
        return modulusBytes - 2 * HASH_LENGTH_BYTES - 2;
    }

    private CryptoException keyInvalid(String detail) {
        return new CryptoException(CryptoErrors.KEY_INVALID, detail);
    }

    /**
     * RSA 密钥对载体：保存已校验的私钥与公钥，仅在本算法内部使用。
     *
     * @param privateKey RSA CRT 私钥
     * @param publicKey  RSA 公钥
     * @author kewen
     * @since 2026-12-31
     */
    private record RsaKeyPair(RSAPrivateCrtKey privateKey, RSAPublicKey publicKey) implements AsymmetricKeyPair {
    }
}
