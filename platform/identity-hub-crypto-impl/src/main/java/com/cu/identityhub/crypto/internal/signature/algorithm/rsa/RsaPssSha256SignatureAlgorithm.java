package com.cu.identityhub.crypto.internal.signature.algorithm.rsa;

import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.crypto.internal.signature.algorithm.SignatureAlgorithmProvider;
import com.cu.identityhub.crypto.internal.signature.algorithm.SignatureKeyMaterial;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.PSSParameterSpec;
import java.security.spec.X509EncodedKeySpec;

/**
 * RSA-PSS-SHA256 签名验签实现：基于 JDK 原生 JCA，密钥至少 2048 位，
 * 摘要与 MGF1 均使用 SHA-256，PSS salt 固定 32 字节。
 *
 * <p>公钥为必需材料，私钥可选以支持纯验签；解析 PKCS#8 与 X.509 SPKI DER 并校验公私钥匹配。
 * 签名/验签失败统一转换为固定安全文案的加密异常，不泄露密钥、待签字节或签名值；
 * 不做外部协议互通、信封布局或密钥轮转。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class RsaPssSha256SignatureAlgorithm implements SignatureAlgorithmProvider {

    /** 信封与密钥环使用的算法标识。 */
    public static final String ALGORITHM_ID = "RSA_PSS_SHA256";

    /** RSA 最小密钥位数。 */
    private static final int MIN_KEY_BITS = 2048;

    /** PSS 摘要与 MGF1 使用的摘要算法名。 */
    private static final String HASH_ALGORITHM = "SHA-256";

    /** PSS 固定 salt 长度（字节）。 */
    private static final int SALT_LENGTH_BYTES = 32;

    /** JCA RSASSA-PSS 签名变换名。 */
    private static final String TRANSFORMATION = "RSASSA-PSS";

    /** 密钥算法名。 */
    private static final String KEY_ALGORITHM = "RSA";

    /** 安全随机数生成器，用于签名随机 salt。 */
    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    public String algorithmId() {
        return ALGORITHM_ID;
    }

    @Override
    public SignatureKeyMaterial parseKeyMaterial(byte[] privateKeyDer, byte[] publicKeyDer) {
        if (publicKeyDer == null || publicKeyDer.length == 0) {
            throw keyInvalid("public key is incomplete");
        }
        // null 表示纯验签（允许），空数组表示配了却为空（非法）：两者语义不同，不能都当「没有私钥」放行。
        if (privateKeyDer != null && privateKeyDer.length == 0) {
            throw keyInvalid("private key is invalid");
        }
        PublicKey parsedPublic;
        PrivateKey parsedPrivate = null;
        try {
            KeyFactory keyFactory = KeyFactory.getInstance(KEY_ALGORITHM);
            parsedPublic = keyFactory.generatePublic(new X509EncodedKeySpec(publicKeyDer));
            if (privateKeyDer != null) {
                parsedPrivate = keyFactory.generatePrivate(new PKCS8EncodedKeySpec(privateKeyDer));
            }
        } catch (GeneralSecurityException | RuntimeException e) {
            throw keyInvalid("key material is invalid");
        }
        if (!(parsedPublic instanceof RSAPublicKey rsaPublic)) {
            throw keyInvalid("key material is invalid");
        }
        if (rsaPublic.getModulus().bitLength() < MIN_KEY_BITS) {
            throw keyInvalid("RSA key size is too small");
        }
        RSAPrivateCrtKey rsaPrivate = null;
        if (parsedPrivate != null) {
            if (!(parsedPrivate instanceof RSAPrivateCrtKey candidate)) {
                throw keyInvalid("key material is invalid");
            }
            if (candidate.getModulus().bitLength() < MIN_KEY_BITS) {
                throw keyInvalid("RSA key size is too small");
            }
            // 公钥必须是私钥对应的那一把，否则验签必然失败且说明配置材料配错。
            if (!candidate.getModulus().equals(rsaPublic.getModulus())
                    || !candidate.getPublicExponent().equals(rsaPublic.getPublicExponent())) {
                throw keyInvalid("key pair does not match");
            }
            rsaPrivate = candidate;
        }
        return new RsaSignatureKeyMaterial(rsaPublic, rsaPrivate);
    }

    @Override
    public byte[] sign(SignatureKeyMaterial keyMaterial, byte[] signedBytes) {
        RsaSignatureKeyMaterial rsaKey = requireKeyMaterial(keyMaterial);
        // 纯验签材料被误用于签名归 KEY_UNAVAILABLE（配置不具备私钥能力）而非签名运算失败，
        // 让调用方能把「配错成纯验签」与「运算故障」分开处置。
        if (rsaKey.privateKey() == null) {
            throw new CryptoException(CryptoErrors.KEY_UNAVAILABLE, "signing private key is unavailable");
        }
        if (signedBytes == null || signedBytes.length == 0) {
            throw new CryptoException(CryptoErrors.SIGN_FAILED, "signed data must not be empty");
        }
        try {
            Signature signature = Signature.getInstance(TRANSFORMATION);
            signature.setParameter(pssSpec());
            signature.initSign(rsaKey.privateKey(), secureRandom);
            signature.update(signedBytes);
            return signature.sign();
        } catch (GeneralSecurityException | RuntimeException e) {
            throw new CryptoException(CryptoErrors.SIGN_FAILED, "signature operation failed");
        }
    }

    @Override
    public void verify(SignatureKeyMaterial keyMaterial, byte[] signedBytes, byte[] signatureBytes) {
        RsaSignatureKeyMaterial rsaKey = requireKeyMaterial(keyMaterial);
        if (signedBytes == null || signedBytes.length == 0) {
            throw signatureInvalid();
        }
        // PSS 签名恒为一个 RSA 块（模长字节）：长度不对不可能验过，先统一判无效，
        // 不把长度问题留给 JCA 给出实现相关的异常形态。
        int modulusBytes = (rsaKey.publicKey().getModulus().bitLength() + 7) / 8;
        if (signatureBytes == null || signatureBytes.length != modulusBytes) {
            throw signatureInvalid();
        }
        boolean verified;
        try {
            Signature signature = Signature.getInstance(TRANSFORMATION);
            signature.setParameter(pssSpec());
            signature.initVerify(rsaKey.publicKey());
            signature.update(signedBytes);
            verified = signature.verify(signatureBytes);
        } catch (GeneralSecurityException | RuntimeException e) {
            throw signatureInvalid();
        }
        if (!verified) {
            throw signatureInvalid();
        }
    }

    private RsaSignatureKeyMaterial requireKeyMaterial(SignatureKeyMaterial keyMaterial) {
        if (!(keyMaterial instanceof RsaSignatureKeyMaterial rsaKey)) {
            throw keyInvalid("key material is invalid");
        }
        return rsaKey;
    }

    private PSSParameterSpec pssSpec() {
        // 签名与验签共用同一固定参数（SHA-256/MGF1-SHA-256/32 字节 salt/尾字节 1）：
        // 任一侧改参数都会让历史签名集体验签失败，故参数变更等同协议变更，须连信封版本一起演进。
        return new PSSParameterSpec(HASH_ALGORITHM, "MGF1",
                MGF1ParameterSpec.SHA256, SALT_LENGTH_BYTES, 1);
    }

    private CryptoException keyInvalid(String detail) {
        return new CryptoException(CryptoErrors.KEY_INVALID, detail);
    }

    private CryptoException signatureInvalid() {
        return new CryptoException(CryptoErrors.SIGNATURE_INVALID, "signature verification failed");
    }

    /**
     * RSA 签名密钥材料载体：保存已校验的公钥与可选私钥，仅在本算法内部使用。
     *
     * @param publicKey  RSA 公钥
     * @param privateKey RSA 私钥；纯验签时为 null
     * @author kewen
     * @since 2026-12-31
     */
    private record RsaSignatureKeyMaterial(RSAPublicKey publicKey,
                                           RSAPrivateCrtKey privateKey) implements SignatureKeyMaterial {

        @Override
        public boolean hasPrivateKey() {
            return privateKey != null;
        }
    }
}
