package com.cu.identityhub.host.crypto.internal.signature;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import com.cu.identityhub.host.crypto.internal.signature.algorithm.SignatureAlgorithmRegistry;
import com.cu.identityhub.host.crypto.internal.signature.algorithm.rsa.RsaPssSha256SignatureAlgorithm;
import com.cu.identityhub.host.crypto.internal.signature.algorithm.sm2.Sm2Sm3SignatureAlgorithm;
import org.bouncycastle.asn1.gm.GMNamedCurves;
import org.bouncycastle.asn1.x9.X9ECParameters;
import org.bouncycastle.crypto.AsymmetricCipherKeyPair;
import org.bouncycastle.crypto.generators.ECKeyPairGenerator;
import org.bouncycastle.crypto.params.ECDomainParameters;
import org.bouncycastle.crypto.params.ECKeyGenerationParameters;
import org.bouncycastle.crypto.util.PrivateKeyInfoFactory;
import org.bouncycastle.crypto.util.SubjectPublicKeyInfoFactory;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证非对称文本签名服务：ihs1 信封字段、信封头与签名绑定、版本轮转、纯验签、错误脱敏与能力边界。
 *
 * @author kewen
 * @since 2026-12-31
 */
class DefaultSignatureServiceTest {

    private static final String RSA_ALGORITHM = "RSA_PSS_SHA256";
    private static final String SM2_ALGORITHM = "SM2_SM3";
    private static final String PLAINTEXT = "signature-secret-明文";

    private static final KeyMaterial RSA_V1 = rsaKeyMaterial(2048);
    private static final KeyMaterial RSA_V2 = rsaKeyMaterial(2048);
    private static final KeyMaterial SM2_V1 = sm2KeyMaterial();
    private static final KeyMaterial SM2_V2 = sm2KeyMaterial();

    @Test
    void signsWithIhs1EnvelopeAndVerifiesForBothAlgorithms() {
        DefaultSignatureService service = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v1", true, Map.of("v1", material(RSA_V1))),
                "sm2-key", definition(SM2_ALGORITHM, "v1", true, Map.of("v1", material(SM2_V1)))));

        assertRoundTrip(service, "rsa-key", "ihs1.RSA_PSS_SHA256.rsa-key.v1.");
        assertRoundTrip(service, "sm2-key", "ihs1.SM2_SM3.sm2-key.v1.");
    }

    @Test
    void keepsHistoricalVersionsVerifiableAndSupportsPublicOnlyVerification() {
        DefaultSignatureService v1Only = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v1", true, Map.of("v1", material(RSA_V1))),
                "sm2-key", definition(SM2_ALGORITHM, "v1", true, Map.of("v1", material(SM2_V1)))));
        String oldRsa = v1Only.signText("rsa-key", PLAINTEXT);
        String oldSm2 = v1Only.signText("sm2-key", PLAINTEXT);

        Map<String, SignatureKeyProperties.KeyMaterial> rsaRotated = new LinkedHashMap<>();
        rsaRotated.put("v1", publicMaterial(RSA_V1));
        rsaRotated.put("v2", material(RSA_V2));
        Map<String, SignatureKeyProperties.KeyMaterial> sm2Rotated = new LinkedHashMap<>();
        sm2Rotated.put("v1", publicMaterial(SM2_V1));
        sm2Rotated.put("v2", material(SM2_V2));
        DefaultSignatureService rotated = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v2", true, rsaRotated),
                "sm2-key", definition(SM2_ALGORITHM, "v2", true, sm2Rotated)));

        rotated.verifyText("rsa-key", PLAINTEXT, oldRsa);
        rotated.verifyText("sm2-key", PLAINTEXT, oldSm2);
        assertThat(rotated.signText("rsa-key", PLAINTEXT))
                .startsWith("ihs1.RSA_PSS_SHA256.rsa-key.v2.");
        assertThat(rotated.signText("sm2-key", PLAINTEXT))
                .startsWith("ihs1.SM2_SM3.sm2-key.v2.");

        DefaultSignatureService verifyOnly = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, null, true, rsaRotated),
                "sm2-key", definition(SM2_ALGORITHM, null, true, sm2Rotated)));
        verifyOnly.verifyText("rsa-key", PLAINTEXT, oldRsa);
        verifyOnly.verifyText("sm2-key", PLAINTEXT, oldSm2);
        assertFailure(() -> verifyOnly.signText("rsa-key", PLAINTEXT), CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> verifyOnly.signText("sm2-key", PLAINTEXT), CryptoErrors.KEY_UNAVAILABLE.code());

        DefaultSignatureService removedOld = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v2", true, Map.of("v2", material(RSA_V2))),
                "sm2-key", definition(SM2_ALGORITHM, "v2", true, Map.of("v2", material(SM2_V2)))));
        assertFailure(() -> removedOld.verifyText("rsa-key", PLAINTEXT, oldRsa),
                CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> removedOld.verifyText("sm2-key", PLAINTEXT, oldSm2),
                CryptoErrors.KEY_UNAVAILABLE.code());
    }

    @Test
    void rejectsTamperedHeaderPayloadTextAndMismatchedAlgorithm() {
        DefaultSignatureService service = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v1", true, Map.of("v1", material(RSA_V1))),
                "sm2-key", definition(SM2_ALGORITHM, "v1", true, Map.of("v1", material(SM2_V1))),
                "other-key", definition(RSA_ALGORITHM, "v1", true, Map.of("v1", material(RSA_V2)))));

        for (String keyName : List.of("rsa-key", "sm2-key")) {
            String signed = service.signText(keyName, PLAINTEXT);
            String[] parts = signed.split("\\.", -1);

            String wrongKeyId = String.join(".", parts[0], parts[1], parts[2], "removed-v1", parts[4]);
            assertFailure(() -> service.verifyText(keyName, PLAINTEXT, wrongKeyId),
                    CryptoErrors.KEY_UNAVAILABLE.code());

            String wrongAlgorithm = String.join(".", parts[0], "OTHER_ALG", parts[2], parts[3], parts[4]);
            assertFailure(() -> service.verifyText(keyName, PLAINTEXT, wrongAlgorithm),
                    CryptoErrors.ALGORITHM_UNSUPPORTED.code());

            String wrongKeyName = String.join(".", parts[0], parts[1], "other-key", parts[3], parts[4]);
            assertFailure(() -> service.verifyText(keyName, PLAINTEXT, wrongKeyName),
                    CryptoErrors.ENVELOPE_INVALID.code());
            assertFailure(() -> service.verifyText("other-key", PLAINTEXT, signed),
                    CryptoErrors.ENVELOPE_INVALID.code());

            assertFailure(() -> service.verifyText(keyName, PLAINTEXT, tamperSignature(parts)),
                    CryptoErrors.SIGNATURE_INVALID.code());
            assertFailure(() -> service.verifyText(keyName, PLAINTEXT + "x", signed),
                    CryptoErrors.SIGNATURE_INVALID.code());
        }
    }

    @Test
    void bindsKeyIdIntoSignatureEvenWhenVersionsReuseMaterial() {
        Map<String, SignatureKeyProperties.KeyMaterial> shared = new LinkedHashMap<>();
        shared.put("v1", material(RSA_V1));
        shared.put("v2", material(RSA_V1));
        DefaultSignatureService service = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v1", true, shared)));
        String signed = service.signText("rsa-key", PLAINTEXT);
        String[] parts = signed.split("\\.", -1);

        String forged = String.join(".", parts[0], parts[1], parts[2], "v2", parts[4]);
        assertFailure(() -> service.verifyText("rsa-key", PLAINTEXT, forged),
                CryptoErrors.SIGNATURE_INVALID.code());
    }

    @Test
    void rejectsEmptyPlaintextUnknownKeysAndUnregisteredAlgorithms() {
        DefaultSignatureService service = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v1", true, Map.of("v1", material(RSA_V1)))));

        assertFailure(() -> service.signText("rsa-key", ""), CryptoErrors.SIGN_FAILED.code());
        assertFailure(() -> service.signText("rsa-key", null), CryptoErrors.SIGN_FAILED.code());
        assertFailure(() -> service.signText("missing", "value"), CryptoErrors.KEY_UNAVAILABLE.code());
        assertFailure(() -> service.verifyText("rsa-key", "", "any"), CryptoErrors.SIGNATURE_INVALID.code());
        assertFailure(() -> service.verifyText("rsa-key", null, "any"),
                CryptoErrors.SIGNATURE_INVALID.code());
        assertFailure(() -> service.verifyText("rsa-key", PLAINTEXT, ""),
                CryptoErrors.ENVELOPE_INVALID.code());
        assertFailure(() -> service.verifyText("rsa-key", PLAINTEXT, null),
                CryptoErrors.ENVELOPE_INVALID.code());

        DefaultSignatureService unknownAlgorithm = service(Map.of(
                "broken-key", definition("UNKNOWN_ALG", "v1", false, Map.of("v1", material(RSA_V1)))));
        assertFailure(() -> unknownAlgorithm.signText("broken-key", "value"),
                CryptoErrors.ALGORITHM_UNSUPPORTED.code());
    }

    @Test
    void rejectsInvalidOrMismatchedKeyMaterialOnUse() {
        DefaultSignatureService mismatchedRsa = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v1", false,
                        Map.of("v1", material(RSA_V1.privateDer(), RSA_V2.publicDer())))));
        assertFailure(() -> mismatchedRsa.signText("rsa-key", PLAINTEXT), CryptoErrors.KEY_INVALID.code());

        DefaultSignatureService mismatchedSm2 = service(Map.of(
                "sm2-key", definition(SM2_ALGORITHM, "v1", false,
                        Map.of("v1", material(SM2_V1.privateDer(), SM2_V2.publicDer())))));
        assertFailure(() -> mismatchedSm2.signText("sm2-key", PLAINTEXT), CryptoErrors.KEY_INVALID.code());

        SignatureKeyProperties.KeyMaterial invalidBase64 = new SignatureKeyProperties.KeyMaterial();
        invalidBase64.setPrivateKey("not-base64!");
        invalidBase64.setPublicKey("not-base64!");
        DefaultSignatureService invalidMaterial = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v1", false, Map.of("v1", invalidBase64))));
        assertFailure(() -> invalidMaterial.signText("rsa-key", PLAINTEXT), CryptoErrors.KEY_INVALID.code());

        DefaultSignatureService publicOnlyActive = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v1", false, Map.of("v1", publicMaterial(RSA_V1)))));
        assertFailure(() -> publicOnlyActive.signText("rsa-key", PLAINTEXT),
                CryptoErrors.KEY_UNAVAILABLE.code());
    }

    @Test
    void errorMessagesDoNotLeakSecrets() {
        DefaultSignatureService service = service(Map.of(
                "rsa-key", definition(RSA_ALGORITHM, "v1", true, Map.of("v1", material(RSA_V1)))));
        String signed = service.signText("rsa-key", PLAINTEXT);
        String tampered = tamperSignature(signed.split("\\.", -1));

        CryptoException exception = catchCrypto(() -> service.verifyText("rsa-key", PLAINTEXT, tampered));
        assertThat(exception.getCode()).isEqualTo(CryptoErrors.SIGNATURE_INVALID.code());
        assertThat(exception.getMessage())
                .doesNotContain(PLAINTEXT)
                .doesNotContain(RSA_V1.privateKeyBase64())
                .doesNotContain(signed)
                .doesNotContain(tampered);
    }

    private void assertRoundTrip(DefaultSignatureService service, String keyName, String prefix) {
        String first = service.signText(keyName, PLAINTEXT);
        String second = service.signText(keyName, PLAINTEXT);
        assertThat(first).startsWith(prefix).doesNotContain(PLAINTEXT);
        assertThat(first.split("\\.", -1)).hasSize(5);
        assertThat(first).isNotEqualTo(second);
        service.verifyText(keyName, PLAINTEXT, first);
        service.verifyText(keyName, PLAINTEXT, second);
    }

    private DefaultSignatureService service(Map<String, SignatureKeyProperties.KeyDefinition> definitions) {
        SignatureKeyProperties properties = new SignatureKeyProperties();
        properties.setKeys(new LinkedHashMap<>(definitions));
        SignatureAlgorithmRegistry registry = new SignatureAlgorithmRegistry(List.of(
                new RsaPssSha256SignatureAlgorithm(), new Sm2Sm3SignatureAlgorithm()));
        return new DefaultSignatureService(new SignatureKeyRing(properties, registry), registry);
    }

    private SignatureKeyProperties.KeyDefinition definition(
            String algorithm, String activeKeyId, boolean required,
            Map<String, SignatureKeyProperties.KeyMaterial> materials) {
        SignatureKeyProperties.KeyDefinition definition = new SignatureKeyProperties.KeyDefinition();
        definition.setAlgorithm(algorithm);
        definition.setActiveKeyId(activeKeyId);
        definition.setRequired(required);
        definition.setMaterials(new LinkedHashMap<>(materials));
        return definition;
    }

    private SignatureKeyProperties.KeyMaterial material(KeyMaterial keyMaterial) {
        return material(keyMaterial.privateDer(), keyMaterial.publicDer());
    }

    private SignatureKeyProperties.KeyMaterial publicMaterial(KeyMaterial keyMaterial) {
        return material(null, keyMaterial.publicDer());
    }

    private SignatureKeyProperties.KeyMaterial material(byte[] privateDer, byte[] publicDer) {
        SignatureKeyProperties.KeyMaterial material = new SignatureKeyProperties.KeyMaterial();
        material.setPrivateKey(privateDer == null ? null : Base64.getEncoder().encodeToString(privateDer));
        material.setPublicKey(Base64.getEncoder().encodeToString(publicDer));
        return material;
    }

    private String tamperSignature(String[] parts) {
        byte[] signature = Base64.getUrlDecoder().decode(parts[4]);
        byte[] tampered = Arrays.copyOf(signature, signature.length);
        tampered[tampered.length - 1] ^= 0x01;
        return String.join(".", parts[0], parts[1], parts[2], parts[3],
                Base64.getUrlEncoder().withoutPadding().encodeToString(tampered));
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

    private static KeyMaterial rsaKeyMaterial(int bits) {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(bits);
            KeyPair keyPair = generator.generateKeyPair();
            return new KeyMaterial(keyPair.getPrivate().getEncoded(), keyPair.getPublic().getEncoded());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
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
     * 测试用 DER 编码密钥对材料。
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
    }
}
