package com.cu.identityhub.crypto.internal.signature.algorithm.sm2;

import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.crypto.internal.signature.algorithm.SignatureAlgorithmProvider;
import com.cu.identityhub.crypto.internal.signature.algorithm.SignatureKeyMaterial;
import org.bouncycastle.asn1.gm.GMNamedCurves;
import org.bouncycastle.asn1.x9.X9ECParameters;
import org.bouncycastle.crypto.params.ECDomainParameters;
import org.bouncycastle.crypto.params.ECPrivateKeyParameters;
import org.bouncycastle.crypto.params.ECPublicKeyParameters;
import org.bouncycastle.crypto.params.ParametersWithID;
import org.bouncycastle.crypto.params.ParametersWithRandom;
import org.bouncycastle.crypto.signers.SM2Signer;
import org.bouncycastle.crypto.signers.StandardDSAEncoding;
import org.bouncycastle.crypto.util.PrivateKeyFactory;
import org.bouncycastle.crypto.util.PublicKeyFactory;
import org.bouncycastle.math.ec.ECPoint;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

/**
 * 国密 SM2 签名验签实现：使用 BouncyCastle 轻量 API，曲线固定为 {@code sm2p256v1}，
 * 摘要为 SM3，签名编码为 ASN.1 DER {@code (r, s)}，用户 ID 固定标准默认值。
 *
 * <p>公钥为必需材料，私钥可选以支持纯验签；解析 PKCS#8 与 X.509 SPKI DER，校验曲线与私钥标量，
 * 有私钥时以 {@code Q = [d]G} 校验密钥对匹配，不注册全局 JCA provider。失败统一转换为固定安全文案的
 * 加密异常，不泄露密钥、待签字节或签名值。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class Sm2Sm3SignatureAlgorithm implements SignatureAlgorithmProvider {

    /** 信封与密钥环使用的算法标识。 */
    public static final String ALGORITHM_ID = "SM2_SM3";

    /** SM2 推荐曲线名。 */
    private static final String CURVE_NAME = "sm2p256v1";

    /** SM2 签名标准默认用户 ID。 */
    private static final byte[] DEFAULT_USER_ID =
            "1234567812345678".getBytes(StandardCharsets.US_ASCII);

    /** SM2 曲线定义域（曲线、基点、阶与余因子）。 */
    private static final ECDomainParameters SM2_DOMAIN = createDomain();

    /** 安全随机数生成器，用于签名随机数。 */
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
    public SignatureKeyMaterial parseKeyMaterial(byte[] privateKeyDer, byte[] publicKeyDer) {
        if (publicKeyDer == null || publicKeyDer.length == 0) {
            throw keyInvalid("public key is incomplete");
        }
        if (privateKeyDer != null && privateKeyDer.length == 0) {
            throw keyInvalid("private key is invalid");
        }
        org.bouncycastle.crypto.params.AsymmetricKeyParameter privateParameter = null;
        org.bouncycastle.crypto.params.AsymmetricKeyParameter publicParameter;
        try {
            publicParameter = PublicKeyFactory.createKey(publicKeyDer);
            if (privateKeyDer != null) {
                privateParameter = PrivateKeyFactory.createKey(privateKeyDer);
            }
        } catch (IOException | RuntimeException e) {
            throw keyInvalid("key material is invalid");
        }
        if (privateParameter != null && !(privateParameter instanceof ECPrivateKeyParameters)) {
            throw keyInvalid("key material is invalid");
        }
        if (!(publicParameter instanceof ECPublicKeyParameters ecPublic)) {
            throw keyInvalid("key material is invalid");
        }
        if (!isSm2Domain(ecPublic.getParameters())) {
            throw keyInvalid("SM2 curve is required");
        }
        ECPoint publicPoint = ecPublic.getQ();
        // 无穷远点/null 不是合法公钥点：此类材料若放行会在验签时以难懂的运算异常失败，故解析期先拒。
        if (publicPoint == null || publicPoint.isInfinity()) {
            throw keyInvalid("key material is invalid");
        }
        publicPoint = publicPoint.normalize();
        ECPrivateKeyParameters normalizedPrivate = null;
        if (privateParameter != null) {
            ECPrivateKeyParameters ecPrivate = (ECPrivateKeyParameters) privateParameter;
            if (!isSm2Domain(ecPrivate.getParameters())) {
                throw keyInvalid("SM2 curve is required");
            }
            // 私钥标量必须落在 [1, n)：0 或越界阶的材料不是合法私钥，[d]G 推导也无意义，先在此拒绝。
            BigInteger privateScalar = ecPrivate.getD();
            if (privateScalar == null || privateScalar.signum() <= 0
                    || privateScalar.compareTo(SM2_DOMAIN.getN()) >= 0) {
                throw keyInvalid("key material is invalid");
            }
            ECPoint expectedPublic = SM2_DOMAIN.getG().multiply(privateScalar).normalize();
            // 公钥点必须等于由私钥标量推导的 [d]G，否则说明公私钥不属于同一密钥对。
            if (!expectedPublic.equals(publicPoint)) {
                throw keyInvalid("key pair does not match");
            }
            normalizedPrivate = new ECPrivateKeyParameters(privateScalar, SM2_DOMAIN);
        }
        return new Sm2SignatureKeyMaterial(new ECPublicKeyParameters(publicPoint, SM2_DOMAIN),
                normalizedPrivate);
    }

    @Override
    public byte[] sign(SignatureKeyMaterial keyMaterial, byte[] signedBytes) {
        Sm2SignatureKeyMaterial sm2Key = requireKeyMaterial(keyMaterial);
        if (sm2Key.privateKey() == null) {
            throw new CryptoException(CryptoErrors.KEY_UNAVAILABLE, "signing private key is unavailable");
        }
        if (signedBytes == null || signedBytes.length == 0) {
            throw new CryptoException(CryptoErrors.SIGN_FAILED, "signed data must not be empty");
        }
        try {
            SM2Signer signer = new SM2Signer(StandardDSAEncoding.INSTANCE);
            signer.init(true, new ParametersWithID(
                    new ParametersWithRandom(sm2Key.privateKey(), secureRandom), DEFAULT_USER_ID));
            signer.update(signedBytes, 0, signedBytes.length);
            // 签名走标准默认用户 ID 且输出 ASN.1 DER (r,s)：两端 ID 不一致验签必然失败，
            // 故把 ID 固定为常量与标准工具默认实现对齐，而不是读配置造成互通漂移。
            return signer.generateSignature();
        } catch (org.bouncycastle.crypto.CryptoException | RuntimeException e) {
            throw new CryptoException(CryptoErrors.SIGN_FAILED, "signature operation failed");
        }
    }

    @Override
    public void verify(SignatureKeyMaterial keyMaterial, byte[] signedBytes, byte[] signatureBytes) {
        Sm2SignatureKeyMaterial sm2Key = requireKeyMaterial(keyMaterial);
        if (signedBytes == null || signedBytes.length == 0
                || signatureBytes == null || signatureBytes.length == 0) {
            throw signatureInvalid();
        }
        boolean verified;
        try {
            SM2Signer signer = new SM2Signer(StandardDSAEncoding.INSTANCE);
            signer.init(false, new ParametersWithID(sm2Key.publicKey(), DEFAULT_USER_ID));
            signer.update(signedBytes, 0, signedBytes.length);
            verified = signer.verifySignature(signatureBytes);
        } catch (RuntimeException e) {
            // 畸形 DER 签名会由 BC 抛运行时异常，验签侧统一归「签名无效」，
            // 不让解析失败与验签不符成为可区分的探测信号。
            throw signatureInvalid();
        }
        if (!verified) {
            throw signatureInvalid();
        }
    }

    private Sm2SignatureKeyMaterial requireKeyMaterial(SignatureKeyMaterial keyMaterial) {
        if (!(keyMaterial instanceof Sm2SignatureKeyMaterial sm2Key)) {
            throw keyInvalid("key material is invalid");
        }
        return sm2Key;
    }

    private boolean isSm2Domain(ECDomainParameters parameters) {
        return parameters != null
                && SM2_DOMAIN.getN().equals(parameters.getN())
                && SM2_DOMAIN.getCurve().equals(parameters.getCurve());
    }

    private CryptoException keyInvalid(String detail) {
        return new CryptoException(CryptoErrors.KEY_INVALID, detail);
    }

    private CryptoException signatureInvalid() {
        return new CryptoException(CryptoErrors.SIGNATURE_INVALID, "signature verification failed");
    }

    /**
     * SM2 签名密钥材料载体：保存已校验的公钥与可选私钥，仅在本算法内部使用。
     *
     * @param publicKey  EC 公钥参数
     * @param privateKey EC 私钥参数；纯验签时为 null
     * @author kewen
     * @since 2026-12-31
     */
    private record Sm2SignatureKeyMaterial(ECPublicKeyParameters publicKey,
                                           ECPrivateKeyParameters privateKey) implements SignatureKeyMaterial {

        @Override
        public boolean hasPrivateKey() {
            return privateKey != null;
        }
    }
}
