package com.cu.identityhub.crypto.internal.asymmetric.algorithm.sm2;

import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.AsymmetricAlgorithmProvider;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.AsymmetricKeyPair;
import org.bouncycastle.asn1.gm.GMNamedCurves;
import org.bouncycastle.asn1.x9.X9ECParameters;
import org.bouncycastle.crypto.InvalidCipherTextException;
import org.bouncycastle.crypto.engines.SM2Engine;
import org.bouncycastle.crypto.params.AsymmetricKeyParameter;
import org.bouncycastle.crypto.params.ECDomainParameters;
import org.bouncycastle.crypto.params.ECPrivateKeyParameters;
import org.bouncycastle.crypto.params.ECPublicKeyParameters;
import org.bouncycastle.crypto.params.ParametersWithRandom;
import org.bouncycastle.crypto.util.PrivateKeyFactory;
import org.bouncycastle.crypto.util.PublicKeyFactory;
import org.bouncycastle.math.ec.ECPoint;

import java.io.IOException;
import java.math.BigInteger;
import java.security.SecureRandom;

/**
 * 国密 SM2 非对称公钥块加解密实现：使用 BouncyCastle 轻量 API，曲线固定为 {@code sm2p256v1}，
 * 密文布局为 C1C3C2（C1 保持未压缩点前缀），不注册全局 JCA provider。
 *
 * <p>解析 PKCS#8 DER 私钥与 X.509 SPKI DER 公钥，校验曲线为 sm2p256v1 并以 {@code Q = [d]G}
 * 推导公钥校验密钥对匹配。SM2 标准没有 AAD/label 参数，信封头绑定由服务层严格校验与
 * SM2 C3 摘要共同承担，本实现保留 headerBytes 参数仅为统一算法 SPI。失败统一转换为固定
 * 安全文案的加密异常，不泄露密钥、明文或密文。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class Sm2EncryptionAlgorithm implements AsymmetricAlgorithmProvider {

    /** 信封与密钥环使用的算法标识。 */
    public static final String ALGORITHM_ID = "SM2";

    /** SM2 推荐曲线名。 */
    private static final String CURVE_NAME = "sm2p256v1";

    /** SM2 曲线定义域（曲线、基点、阶与余因子）。 */
    private static final ECDomainParameters SM2_DOMAIN = createDomain();

    /** 安全随机数生成器。 */
    private final SecureRandom secureRandom = new SecureRandom();

    private static ECDomainParameters createDomain() {
        X9ECParameters parameters = GMNamedCurves.getByName(CURVE_NAME);
        return new ECDomainParameters(parameters);
    }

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
        AsymmetricKeyParameter privateParameter;
        AsymmetricKeyParameter publicParameter;
        try {
            privateParameter = PrivateKeyFactory.createKey(privateKeyDer);
            publicParameter = PublicKeyFactory.createKey(publicKeyDer);
        } catch (IOException | RuntimeException e) {
            throw keyInvalid("key material is invalid");
        }
        if (!(privateParameter instanceof ECPrivateKeyParameters ecPrivate)
                || !(publicParameter instanceof ECPublicKeyParameters ecPublic)) {
            throw keyInvalid("key material is invalid");
        }
        if (!isSm2Domain(ecPrivate.getParameters()) || !isSm2Domain(ecPublic.getParameters())) {
            throw keyInvalid("SM2 curve is required");
        }
        // 私钥标量须落在 [1, n)：越界材料推不出合法公钥点，先在此以材料非法拒绝。
        BigInteger privateScalar = ecPrivate.getD();
        if (privateScalar == null || privateScalar.signum() <= 0
                || privateScalar.compareTo(SM2_DOMAIN.getN()) >= 0) {
            throw keyInvalid("key material is invalid");
        }
        ECPoint expectedPublic = SM2_DOMAIN.getG().multiply(privateScalar).normalize();
        ECPoint publicPoint = ecPublic.getQ().normalize();
        // 公钥点必须等于由私钥标量推导的 [d]G，否则说明公私钥不属于同一密钥对。
        if (!expectedPublic.equals(publicPoint)) {
            throw keyInvalid("key pair does not match");
        }
        return new Sm2KeyPair(new ECPrivateKeyParameters(privateScalar, SM2_DOMAIN),
                new ECPublicKeyParameters(publicPoint, SM2_DOMAIN));
    }

    @Override
    public byte[] encrypt(AsymmetricKeyPair keyPair, byte[] plaintext, byte[] headerBytes) {
        Sm2KeyPair sm2KeyPair = requireKeyPair(keyPair);
        if (plaintext == null || plaintext.length == 0) {
            throw new CryptoException(CryptoErrors.ENCRYPT_FAILED, "plaintext must not be empty");
        }
        try {
            // 布局固定 C1C3C2：须与前端 sm-crypto 及外部 SM2 工具的输出约定一致，换布局即换协议。
            SM2Engine engine = new SM2Engine(SM2Engine.Mode.C1C3C2);
            engine.init(true, new ParametersWithRandom(sm2KeyPair.publicKey(), secureRandom));
            // SM2 标准无 AAD/label 参数，headerBytes 在此不参与算法运算，信封头绑定由服务层校验承担。
            return engine.processBlock(plaintext, 0, plaintext.length);
        } catch (InvalidCipherTextException | RuntimeException e) {
            throw new CryptoException(CryptoErrors.ENCRYPT_FAILED, "encryption operation failed");
        }
    }

    @Override
    public byte[] decrypt(AsymmetricKeyPair keyPair, byte[] ciphertext, byte[] headerBytes) {
        Sm2KeyPair sm2KeyPair = requireKeyPair(keyPair);
        if (ciphertext == null || ciphertext.length == 0) {
            throw new CryptoException(CryptoErrors.DECRYPT_FAILED, "ciphertext decryption failed");
        }
        try {
            SM2Engine engine = new SM2Engine(SM2Engine.Mode.C1C3C2);
            engine.init(false, sm2KeyPair.privateKey());
            return engine.processBlock(ciphertext, 0, ciphertext.length);
        } catch (InvalidCipherTextException | RuntimeException e) {
            throw new CryptoException(CryptoErrors.DECRYPT_FAILED, "ciphertext decryption failed");
        }
    }

    private Sm2KeyPair requireKeyPair(AsymmetricKeyPair keyPair) {
        if (!(keyPair instanceof Sm2KeyPair sm2KeyPair)) {
            throw keyInvalid("key material is invalid");
        }
        return sm2KeyPair;
    }

    private boolean isSm2Domain(ECDomainParameters parameters) {
        return parameters != null
                && SM2_DOMAIN.getN().equals(parameters.getN())
                && SM2_DOMAIN.getCurve().equals(parameters.getCurve());
    }

    private CryptoException keyInvalid(String detail) {
        return new CryptoException(CryptoErrors.KEY_INVALID, detail);
    }

    /**
     * SM2 密钥对载体：保存已校验的私钥与公钥参数，仅在本算法内部使用。
     *
     * @param privateKey EC 私钥参数
     * @param publicKey  EC 公钥参数
     * @author kewen
     * @since 2026-12-31
     */
    private record Sm2KeyPair(ECPrivateKeyParameters privateKey,
                              ECPublicKeyParameters publicKey) implements AsymmetricKeyPair {
    }
}
