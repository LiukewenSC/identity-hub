package com.cu.identityhub.crypto.internal.asymmetric;

import com.cu.identityhub.crypto.ActivePublicKey;
import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.AsymmetricAlgorithmRegistry;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.rsa.RsaOaepSha256Algorithm;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.sm2.Sm2EncryptionAlgorithm;
import org.bouncycastle.asn1.gm.GMNamedCurves;
import org.bouncycastle.asn1.x9.X9ECParameters;
import org.bouncycastle.crypto.AsymmetricCipherKeyPair;
import org.bouncycastle.crypto.generators.ECKeyPairGenerator;
import org.bouncycastle.crypto.params.ECDomainParameters;
import org.bouncycastle.crypto.params.ECKeyGenerationParameters;
import org.bouncycastle.crypto.util.PrivateKeyInfoFactory;
import org.bouncycastle.crypto.util.SubjectPublicKeyInfoFactory;
import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证非对称公钥导出服务的 active 版本导出、轮转结果、失败关闭与私钥不泄露边界。
 *
 * @author kewen
 * @since 2026-12-31
 */
class DefaultAsymmetricPublicKeyServiceTest {

    private static final KeyMaterial SM2_V1 = sm2KeyMaterial();
    private static final KeyMaterial SM2_V2 = sm2KeyMaterial();

    @Test
    void exportsActivePublicKeyMetadataWithoutPrivateKey() {
        DefaultAsymmetricPublicKeyService service = service(Map.of(
                "login-credential", definition("v1", true, Map.of("v1", material(SM2_V1)))));

        ActivePublicKey exported = service.activePublicKey("login-credential");

        assertThat(exported.keyName()).isEqualTo("login-credential");
        assertThat(exported.keyId()).isEqualTo("v1");
        assertThat(exported.algorithm()).isEqualTo("SM2");
        assertThat(exported.publicKey()).isEqualTo(SM2_V1.publicKeyBase64());
        assertThat(exported.toString())
                .doesNotContain(SM2_V1.privateKeyBase64())
                .doesNotContain("privateKey");
    }

    @Test
    void exportsRotatedActiveVersion() {
        Map<String, AsymmetricKeyProperties.KeyMaterial> materials = new LinkedHashMap<>();
        materials.put("v1", material(SM2_V1));
        materials.put("v2", material(SM2_V2));
        DefaultAsymmetricPublicKeyService service = service(Map.of(
                "login-credential", definition("v2", true, materials)));

        ActivePublicKey exported = service.activePublicKey("login-credential");

        assertThat(exported.keyId()).isEqualTo("v2");
        assertThat(exported.publicKey()).isEqualTo(SM2_V2.publicKeyBase64());
        assertThat(exported.publicKey()).isNotEqualTo(SM2_V1.publicKeyBase64());
    }

    @Test
    void failsClosedForMissingUnknownOrInvalidMaterial() {
        DefaultAsymmetricPublicKeyService service = service(Map.of(
                "empty", definition("v1", false, Map.of()),
                "bad-base64", definition("v1", false, Map.of("v1", material("not-base64!", "not-base64!"))),
                "mismatch", definition("v1", false, Map.of("v1", material(SM2_V1.privateKeyBase64(),
                        SM2_V2.publicKeyBase64())))));

        assertFailure(() -> service.activePublicKey(null), CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> service.activePublicKey("missing"), CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> service.activePublicKey("empty"), CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> service.activePublicKey("bad-base64"), CryptoErrors.KEY_INVALID.code());
        CryptoException mismatch = catchCrypto(() -> service.activePublicKey("mismatch"));
        assertThat(mismatch.getCode()).isEqualTo(CryptoErrors.KEY_INVALID.code());
        assertThat(mismatch.getMessage()).doesNotContain(SM2_V1.privateKeyBase64());
    }

    private DefaultAsymmetricPublicKeyService service(
            Map<String, AsymmetricKeyProperties.KeyDefinition> definitions) {
        AsymmetricKeyProperties properties = new AsymmetricKeyProperties();
        properties.setKeys(new LinkedHashMap<>(definitions));
        AsymmetricAlgorithmRegistry registry = new AsymmetricAlgorithmRegistry(List.of(
                new RsaOaepSha256Algorithm(), new Sm2EncryptionAlgorithm()));
        return new DefaultAsymmetricPublicKeyService(new AsymmetricKeyRing(properties, registry));
    }

    private AsymmetricKeyProperties.KeyDefinition definition(
            String activeKeyId, boolean required,
            Map<String, AsymmetricKeyProperties.KeyMaterial> materials) {
        AsymmetricKeyProperties.KeyDefinition definition = new AsymmetricKeyProperties.KeyDefinition();
        definition.setAlgorithm("SM2");
        definition.setActiveKeyId(activeKeyId);
        definition.setRequired(required);
        definition.setMaterials(new LinkedHashMap<>(materials));
        return definition;
    }

    private AsymmetricKeyProperties.KeyMaterial material(KeyMaterial keyMaterial) {
        return material(keyMaterial.privateKeyBase64(), keyMaterial.publicKeyBase64());
    }

    private AsymmetricKeyProperties.KeyMaterial material(String privateKey, String publicKey) {
        AsymmetricKeyProperties.KeyMaterial material = new AsymmetricKeyProperties.KeyMaterial();
        material.setPrivateKey(privateKey);
        material.setPublicKey(publicKey);
        return material;
    }

    private void assertFailure(Runnable action, String expectedCode) {
        assertThatThrownBy(action::run)
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(expectedCode);
    }

    private CryptoException catchCrypto(Runnable action) {
        try {
            action.run();
        } catch (CryptoException e) {
            return e;
        }
        throw new AssertionError("Expected CryptoException");
    }

    private static KeyMaterial sm2KeyMaterial() {
        try {
            X9ECParameters parameters = GMNamedCurves.getByName("sm2p256v1");
            ECDomainParameters domain = new ECDomainParameters(parameters);
            ECKeyPairGenerator generator = new ECKeyPairGenerator();
            generator.init(new ECKeyGenerationParameters(domain, new SecureRandom()));
            AsymmetricCipherKeyPair keyPair = generator.generateKeyPair();
            byte[] privateDer = PrivateKeyInfoFactory.createPrivateKeyInfo(keyPair.getPrivate()).getEncoded();
            byte[] publicDer = SubjectPublicKeyInfoFactory
                    .createSubjectPublicKeyInfo(keyPair.getPublic()).getEncoded();
            return new KeyMaterial(privateDer, publicDer);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * 测试用 SM2 密钥对 DER 编码材料。
     *
     * @param privateDer PKCS#8 DER 私钥
     * @param publicDer  X.509 SPKI DER 公钥
     * @author kewen
     * @since 2026-12-31
     */
    private record KeyMaterial(byte[] privateDer, byte[] publicDer) {

        private String privateKeyBase64() {
            return Base64.getEncoder().encodeToString(privateDer);
        }

        private String publicKeyBase64() {
            return Base64.getEncoder().encodeToString(publicDer);
        }
    }
}
