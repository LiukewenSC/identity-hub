package com.cu.identityhub.crypto.internal;

import com.cu.identityhub.crypto.AsymmetricEncryptionService;
import com.cu.identityhub.crypto.AsymmetricPublicKeyService;
import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.crypto.HybridEncryptionService;
import com.cu.identityhub.crypto.SignatureService;
import com.cu.identityhub.crypto.SymmetricEncryptionService;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.AsymmetricAlgorithmProvider;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.AsymmetricKeyPair;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.rsa.RsaOaepSha256Algorithm;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.sm2.Sm2EncryptionAlgorithm;
import com.cu.identityhub.crypto.internal.signature.DefaultSignatureService;
import com.cu.identityhub.crypto.internal.signature.SignatureKeyProperties;
import com.cu.identityhub.crypto.internal.signature.SignatureKeyRing;
import com.cu.identityhub.crypto.internal.signature.algorithm.SignatureAlgorithmProvider;
import com.cu.identityhub.crypto.internal.signature.algorithm.SignatureAlgorithmRegistry;
import com.cu.identityhub.crypto.internal.signature.algorithm.SignatureKeyMaterial;
import com.cu.identityhub.crypto.internal.signature.algorithm.rsa.RsaPssSha256SignatureAlgorithm;
import com.cu.identityhub.crypto.internal.signature.algorithm.sm2.Sm2Sm3SignatureAlgorithm;
import com.cu.identityhub.crypto.internal.symmetric.algorithm.SymmetricAlgorithmProvider;
import com.cu.identityhub.crypto.internal.symmetric.algorithm.SymmetricAlgorithmRegistry;
import com.cu.identityhub.crypto.internal.symmetric.algorithm.aes.Aes128GcmAlgorithm;
import com.cu.identityhub.crypto.internal.symmetric.algorithm.aes.AesGcmAlgorithm;
import com.cu.identityhub.crypto.internal.symmetric.algorithm.chacha.ChaCha20Poly1305Algorithm;
import com.cu.identityhub.crypto.internal.symmetric.algorithm.sm4.Sm4GcmAlgorithm;
import org.bouncycastle.asn1.gm.GMNamedCurves;
import org.bouncycastle.asn1.x9.X9ECParameters;
import org.bouncycastle.crypto.AsymmetricCipherKeyPair;
import org.bouncycastle.crypto.generators.ECKeyPairGenerator;
import org.bouncycastle.crypto.params.ECDomainParameters;
import org.bouncycastle.crypto.params.ECKeyGenerationParameters;
import org.bouncycastle.crypto.util.PrivateKeyInfoFactory;
import org.bouncycastle.crypto.util.SubjectPublicKeyInfoFactory;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证统一加密自动装配：默认 Bean、自定义 Bean 回退、required 启动校验与算法扩展注册。
 *
 * @author kewen
 * @since 2026-12-30
 */
class CryptoAutoConfigurationTest {

    private static final String KEY_DICT = key("0123456789abcdef0123456789abcdef");
    private static final String KEY_SP_CODE = key("fedcba9876543210fedcba9876543210");
    private static final String KEY_16 = key("0123456789abcdef");
    private static final GeneratedKey RSA_V1 = rsaKey();
    private static final GeneratedKey RSA_V2 = rsaKey();
    private static final GeneratedKey SM2_V1 = sm2Key();
    private static final GeneratedKey SM2_V2 = sm2Key();

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CryptoAutoConfiguration.class));

    @Test
    void registersDefaultSymmetricEncryptionServiceWithAesProvider() {
        runner.withPropertyValues(validProperties())
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context).hasSingleBean(SymmetricEncryptionService.class);
                    assertThat(context).hasSingleBean(AesGcmAlgorithm.class);
                    assertThat(context).hasSingleBean(Aes128GcmAlgorithm.class);
                    assertThat(context).hasSingleBean(Sm4GcmAlgorithm.class);
                    assertThat(context).hasSingleBean(ChaCha20Poly1305Algorithm.class);
                    Map<String, SymmetricAlgorithmProvider> providers =
                            context.getBeansOfType(SymmetricAlgorithmProvider.class);
                    assertThat(providers.values())
                            .extracting(SymmetricAlgorithmProvider::algorithmId)
                            .containsExactlyInAnyOrder("AES_256_GCM", "AES_128_GCM", "SM4_GCM",
                                    "CHACHA20_POLY1305");

                    SymmetricEncryptionService service = context.getBean(SymmetricEncryptionService.class);
                    String encrypted = service.encryptText("dictionary", "value");
                    assertThat(encrypted).startsWith("ihc1.AES_256_GCM.dictionary.dict-v1.");
                    assertThat(service.decryptText("dictionary", encrypted)).isEqualTo("value");
                });
    }

    @Test
    void newAlgorithmsRoundTripAndValidateKeyLength() {
        runner.withPropertyValues(
                        "identity-hub.crypto.symmetric.keys.aes128.algorithm=AES_128_GCM",
                        "identity-hub.crypto.symmetric.keys.aes128.active-key-id=aes128-v1",
                        "identity-hub.crypto.symmetric.keys.aes128.required=true",
                        "identity-hub.crypto.symmetric.keys.aes128.materials.aes128-v1=" + KEY_16,
                        "identity-hub.crypto.symmetric.keys.sm4.algorithm=SM4_GCM",
                        "identity-hub.crypto.symmetric.keys.sm4.active-key-id=sm4-v1",
                        "identity-hub.crypto.symmetric.keys.sm4.required=true",
                        "identity-hub.crypto.symmetric.keys.sm4.materials.sm4-v1=" + KEY_16,
                        "identity-hub.crypto.symmetric.keys.chacha.algorithm=CHACHA20_POLY1305",
                        "identity-hub.crypto.symmetric.keys.chacha.active-key-id=chacha-v1",
                        "identity-hub.crypto.symmetric.keys.chacha.required=true",
                        "identity-hub.crypto.symmetric.keys.chacha.materials.chacha-v1=" + KEY_SP_CODE)
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    SymmetricEncryptionService service = context.getBean(SymmetricEncryptionService.class);
                    assertAlgorithmRoundTrip(service, "aes128", "ihc1.AES_128_GCM.aes128.aes128-v1.");
                    assertAlgorithmRoundTrip(service, "sm4", "ihc1.SM4_GCM.sm4.sm4-v1.");
                    assertAlgorithmRoundTrip(service, "chacha", "ihc1.CHACHA20_POLY1305.chacha.chacha-v1.");
                });

        assertStartupFailure(new String[] {
                        "identity-hub.crypto.symmetric.keys.aes128.algorithm=AES_128_GCM",
                        "identity-hub.crypto.symmetric.keys.aes128.active-key-id=aes128-v1",
                        "identity-hub.crypto.symmetric.keys.aes128.required=true",
                        "identity-hub.crypto.symmetric.keys.aes128.materials.aes128-v1=" + KEY_DICT
                }, CryptoErrors.KEY_INVALID.code());
        assertStartupFailure(new String[] {
                        "identity-hub.crypto.symmetric.keys.sm4.algorithm=SM4_GCM",
                        "identity-hub.crypto.symmetric.keys.sm4.active-key-id=sm4-v1",
                        "identity-hub.crypto.symmetric.keys.sm4.required=true",
                        "identity-hub.crypto.symmetric.keys.sm4.materials.sm4-v1=" + KEY_DICT
                }, CryptoErrors.KEY_INVALID.code());
        assertStartupFailure(new String[] {
                        "identity-hub.crypto.symmetric.keys.chacha.algorithm=CHACHA20_POLY1305",
                        "identity-hub.crypto.symmetric.keys.chacha.active-key-id=chacha-v1",
                        "identity-hub.crypto.symmetric.keys.chacha.required=true",
                        "identity-hub.crypto.symmetric.keys.chacha.materials.chacha-v1=" + KEY_16
                }, CryptoErrors.KEY_INVALID.code());
    }

    @Test
    void optionalKeyWithWrongLengthFailsLazily() {
        runner.withPropertyValues(
                        "identity-hub.crypto.symmetric.keys.dictionary.algorithm=SM4_GCM",
                        "identity-hub.crypto.symmetric.keys.dictionary.active-key-id=dict-v1",
                        "identity-hub.crypto.symmetric.keys.dictionary.required=false",
                        "identity-hub.crypto.symmetric.keys.dictionary.materials.dict-v1=" + KEY_DICT)
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    SymmetricEncryptionService service = context.getBean(SymmetricEncryptionService.class);
                    assertThatThrownBy(() -> service.encryptText("dictionary", "value"))
                            .isInstanceOf(CryptoException.class)
                            .extracting(e -> ((CryptoException) e).getCode())
                            .isEqualTo(CryptoErrors.KEY_INVALID.code());
                });
    }

    @Test
    void startsWithoutOptionalDictionaryKeyAndFailsOnlyOnUse() {
        runner.withPropertyValues(
                        "identity-hub.crypto.symmetric.keys.dictionary.algorithm=AES_256_GCM",
                        "identity-hub.crypto.symmetric.keys.dictionary.active-key-id=dict-v1",
                        "identity-hub.crypto.symmetric.keys.dictionary.required=false")
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    SymmetricEncryptionService service = context.getBean(SymmetricEncryptionService.class);
                    assertThatThrownBy(() -> service.encryptText("dictionary", "value"))
                            .isInstanceOf(CryptoException.class)
                            .extracting(e -> ((CryptoException) e).getCode())
                            .isEqualTo(CryptoErrors.KEY_UNAVAILABLE.code());
                });
    }

    @Test
    void requiredKeyMissingOrInvalidRejectsStartup() {
        assertStartupFailure(new String[] {
                        "identity-hub.crypto.symmetric.keys.sp-code.algorithm=AES_256_GCM",
                        "identity-hub.crypto.symmetric.keys.sp-code.active-key-id=spcode-v1",
                        "identity-hub.crypto.symmetric.keys.sp-code.required=true",
                        "identity-hub.crypto.symmetric.keys.sp-code.materials.spcode-v1="
                }, CryptoErrors.KEY_UNAVAILABLE.code());
        assertStartupFailure(new String[] {
                        "identity-hub.crypto.symmetric.keys.sp-code.algorithm=AES_256_GCM",
                        "identity-hub.crypto.symmetric.keys.sp-code.active-key-id=spcode-v1",
                        "identity-hub.crypto.symmetric.keys.sp-code.required=true",
                        "identity-hub.crypto.symmetric.keys.sp-code.materials.spcode-v1=not-base64!"
                }, CryptoErrors.KEY_INVALID.code());
    }

    @Test
    void oldConfigPrefixIsNotBoundAndFailsOnUse() {
        runner.withPropertyValues(
                        "identity-hub.crypto.keys.sp-code.algorithm=AES_256_GCM",
                        "identity-hub.crypto.keys.sp-code.active-key-id=spcode-v1",
                        "identity-hub.crypto.keys.sp-code.required=true",
                        "identity-hub.crypto.keys.sp-code.materials.spcode-v1=" + KEY_SP_CODE)
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    SymmetricEncryptionService service = context.getBean(SymmetricEncryptionService.class);
                    assertThatThrownBy(() -> service.encryptText("sp-code", "value"))
                            .isInstanceOf(CryptoException.class)
                            .extracting(e -> ((CryptoException) e).getCode())
                            .isEqualTo(CryptoErrors.KEY_UNAVAILABLE.code());
                });

        runner.withPropertyValues(
                        "identity-hub.crypto.symmetric.keys.dictionary.algorithm=AES_256_GCM",
                        "identity-hub.crypto.symmetric.keys.dictionary.active-key-id=dict-v1",
                        "identity-hub.crypto.symmetric.keys.dictionary.required=false",
                        "identity-hub.crypto.symmetric.keys.dictionary.materials.dict-v1=" + KEY_DICT)
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    SymmetricEncryptionService service = context.getBean(SymmetricEncryptionService.class);
                    String encrypted = service.encryptText("dictionary", "value");
                    assertThat(encrypted).startsWith("ihc1.AES_256_GCM.dictionary.dict-v1.");
                    assertThat(service.decryptText("dictionary", encrypted)).isEqualTo("value");
                });
    }

    @Test
    void backsOffForCustomSymmetricEncryptionServiceBean() {
        SymmetricEncryptionService custom = new SymmetricEncryptionService() {
            @Override
            public String encryptText(String keyName, String plaintext) {
                return "custom:" + keyName + ":" + plaintext;
            }

            @Override
            public String decryptText(String keyName, String ciphertext) {
                return ciphertext.substring(("custom:" + keyName + ":").length());
            }
        };

        runner.withBean(SymmetricEncryptionService.class, () -> custom)
                .withPropertyValues(validProperties())
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context.getBean(SymmetricEncryptionService.class)).isSameAs(custom);
                    assertThat(context.getBean(SymmetricEncryptionService.class).encryptText("dictionary", "x"))
                            .isEqualTo("custom:dictionary:x");
                });
    }

    @Test
    void dispatchesRegisteredAdditionalAlgorithmWithoutChangingAesBehavior() {
        AesGcmAlgorithm delegate = new AesGcmAlgorithm();
        SymmetricAlgorithmProvider alternate = new SymmetricAlgorithmProvider() {
            @Override
            public String algorithmId() {
                return "AES_ALT";
            }

            @Override
            public int keyLengthBytes() {
                return delegate.keyLengthBytes();
            }

            @Override
            public byte[] encrypt(byte[] keyMaterial, byte[] plaintext, byte[] aad) {
                return delegate.encrypt(keyMaterial, plaintext, aad);
            }

            @Override
            public byte[] decrypt(byte[] keyMaterial, byte[] payload, byte[] aad) {
                return delegate.decrypt(keyMaterial, payload, aad);
            }
        };

        String[] properties = new String[] {
                "identity-hub.crypto.symmetric.keys.dictionary.algorithm=AES_256_GCM",
                "identity-hub.crypto.symmetric.keys.dictionary.active-key-id=dict-v1",
                "identity-hub.crypto.symmetric.keys.dictionary.required=false",
                "identity-hub.crypto.symmetric.keys.dictionary.materials.dict-v1=" + KEY_DICT,
                "identity-hub.crypto.symmetric.keys.alt.algorithm=AES_ALT",
                "identity-hub.crypto.symmetric.keys.alt.active-key-id=alt-v1",
                "identity-hub.crypto.symmetric.keys.alt.required=true",
                "identity-hub.crypto.symmetric.keys.alt.materials.alt-v1=" + KEY_SP_CODE
        };
        runner.withBean(SymmetricAlgorithmProvider.class, () -> alternate)
                .withPropertyValues(properties)
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context.getBeansOfType(SymmetricAlgorithmProvider.class)).hasSize(5);
                    SymmetricEncryptionService service = context.getBean(SymmetricEncryptionService.class);
                    String alternateEnvelope = service.encryptText("alt", "hello");
                    assertThat(alternateEnvelope).startsWith("ihc1.AES_ALT.alt.alt-v1.");
                    assertThat(service.decryptText("alt", alternateEnvelope)).isEqualTo("hello");

                    String aesEnvelope = service.encryptText("dictionary", "world");
                    assertThat(aesEnvelope).startsWith("ihc1.AES_256_GCM.dictionary.dict-v1.");
                    assertThat(service.decryptText("dictionary", aesEnvelope)).isEqualTo("world");
                });

        assertThatThrownBy(() -> new SymmetricAlgorithmRegistry(
                List.of(new AesGcmAlgorithm(), new AesGcmAlgorithm())))
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(CryptoErrors.CONFIG_INVALID.code());
        assertThatThrownBy(() -> new SymmetricAlgorithmRegistry(
                List.of(new Sm4GcmAlgorithm(), new Sm4GcmAlgorithm())))
                .isInstanceOf(CryptoException.class)
                .extracting(e -> ((CryptoException) e).getCode())
                .isEqualTo(CryptoErrors.CONFIG_INVALID.code());
    }

    @Test
    void registersDefaultAsymmetricEncryptionServiceWithProviders() {
        runner.withPropertyValues(validAsymmetricProperties())
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context).hasSingleBean(AsymmetricEncryptionService.class);
                    assertThat(context).hasSingleBean(RsaOaepSha256Algorithm.class);
                    assertThat(context).hasSingleBean(Sm2EncryptionAlgorithm.class);
                    Map<String, AsymmetricAlgorithmProvider> providers =
                            context.getBeansOfType(AsymmetricAlgorithmProvider.class);
                    assertThat(providers.values())
                            .extracting(AsymmetricAlgorithmProvider::algorithmId)
                            .containsExactlyInAnyOrder("RSA_OAEP_SHA256", "SM2");

                    AsymmetricEncryptionService service = context.getBean(AsymmetricEncryptionService.class);
                    String rsaEncrypted = service.encryptText("rsa-key", "value");
                    assertThat(rsaEncrypted).startsWith("iha1.RSA_OAEP_SHA256.rsa-key.rsa-v1.");
                    assertThat(service.decryptText("rsa-key", rsaEncrypted)).isEqualTo("value");
                    String sm2Encrypted = service.encryptText("sm2-key", "value");
                    assertThat(sm2Encrypted).startsWith("iha1.SM2.sm2-key.sm2-v1.");
                    assertThat(service.decryptText("sm2-key", sm2Encrypted)).isEqualTo("value");
                });
    }

    @Test
    void registersDefaultAsymmetricPublicKeyService() {
        runner.withPropertyValues(validAsymmetricProperties())
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context).hasSingleBean(AsymmetricPublicKeyService.class);
                    AsymmetricPublicKeyService service = context.getBean(AsymmetricPublicKeyService.class);
                    assertThat(service.activePublicKey("sm2-key").keyId()).isEqualTo("sm2-v1");
                    assertThat(service.activePublicKey("sm2-key").algorithm()).isEqualTo("SM2");
                    assertThat(service.activePublicKey("sm2-key").publicKey())
                            .isEqualTo(SM2_V1.publicKey());
                    assertThat(service.activePublicKey("sm2-key").toString())
                            .doesNotContain(SM2_V1.privateKey());
                });
    }

    @Test
    void requiredAsymmetricKeyInvalidOrMissingRejectsStartup() {
        assertStartupFailure(new String[] {
                        "identity-hub.crypto.asymmetric.keys.rsa-key.algorithm=RSA_OAEP_SHA256",
                        "identity-hub.crypto.asymmetric.keys.rsa-key.active-key-id=rsa-v1",
                        "identity-hub.crypto.asymmetric.keys.rsa-key.required=true",
                        "identity-hub.crypto.asymmetric.keys.rsa-key.materials.rsa-v1.private-key="
                                + RSA_V1.privateKey(),
                        "identity-hub.crypto.asymmetric.keys.rsa-key.materials.rsa-v1.public-key="
                                + RSA_V2.publicKey()
                }, CryptoErrors.KEY_INVALID.code());
        assertStartupFailure(new String[] {
                        "identity-hub.crypto.asymmetric.keys.sm2-key.algorithm=SM2",
                        "identity-hub.crypto.asymmetric.keys.sm2-key.active-key-id=sm2-v1",
                        "identity-hub.crypto.asymmetric.keys.sm2-key.required=true"
                }, CryptoErrors.KEY_UNAVAILABLE.code());
    }

    @Test
    void optionalAsymmetricKeyMissingStartsAndFailsOnUse() {
        runner.withPropertyValues(
                        "identity-hub.crypto.asymmetric.keys.rsa-key.algorithm=RSA_OAEP_SHA256",
                        "identity-hub.crypto.asymmetric.keys.rsa-key.active-key-id=rsa-v1",
                        "identity-hub.crypto.asymmetric.keys.rsa-key.required=false")
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    AsymmetricEncryptionService service = context.getBean(AsymmetricEncryptionService.class);
                    assertThatThrownBy(() -> service.encryptText("rsa-key", "value"))
                            .isInstanceOf(CryptoException.class)
                            .extracting(e -> ((CryptoException) e).getCode())
                            .isEqualTo(CryptoErrors.KEY_UNAVAILABLE.code());
                    assertThatThrownBy(() -> service.encryptText("missing", "value"))
                            .isInstanceOf(CryptoException.class)
                            .extracting(e -> ((CryptoException) e).getCode())
                            .isEqualTo(CryptoErrors.KEY_UNAVAILABLE.code());
                    HybridEncryptionService hybrid = context.getBean(HybridEncryptionService.class);
                    assertThatThrownBy(() -> hybrid.encryptText("rsa-key", "value"))
                            .isInstanceOf(CryptoException.class)
                            .extracting(e -> ((CryptoException) e).getCode())
                            .isEqualTo(CryptoErrors.KEY_UNAVAILABLE.code());
                    assertThatThrownBy(() -> hybrid.encryptText("missing", "value"))
                            .isInstanceOf(CryptoException.class)
                            .extracting(e -> ((CryptoException) e).getCode())
                            .isEqualTo(CryptoErrors.KEY_UNAVAILABLE.code());
                });
    }

    @Test
    void registersDefaultHybridEncryptionServiceWithDefaultContentAlgorithm() {
        runner.withPropertyValues(validAsymmetricProperties())
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context).hasSingleBean(HybridEncryptionService.class);
                    HybridEncryptionService service = context.getBean(HybridEncryptionService.class);

                    String rsaEncrypted = service.encryptText("rsa-key", "hybrid-value");
                    assertThat(rsaEncrypted)
                            .startsWith("ihh1.RSA_OAEP_SHA256.AES_256_GCM.rsa-key.rsa-v1.");
                    assertThat(service.decryptText("rsa-key", rsaEncrypted)).isEqualTo("hybrid-value");

                    String sm2Encrypted = service.encryptText("sm2-key", "hybrid-value");
                    assertThat(sm2Encrypted)
                            .startsWith("ihh1.SM2.AES_256_GCM.sm2-key.sm2-v1.");
                    assertThat(service.decryptText("sm2-key", sm2Encrypted)).isEqualTo("hybrid-value");
                });
    }

    @Test
    void bindsConfiguredHybridContentAlgorithm() {
        runner.withPropertyValues(concat(validAsymmetricProperties(), new String[] {
                        "identity-hub.crypto.hybrid.keys.rsa-key.content-algorithm=SM4_GCM"
                }))
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    HybridEncryptionService service = context.getBean(HybridEncryptionService.class);
                    String encrypted = service.encryptText("rsa-key", "hybrid-value");
                    assertThat(encrypted)
                            .startsWith("ihh1.RSA_OAEP_SHA256.SM4_GCM.rsa-key.rsa-v1.");
                    assertThat(service.decryptText("rsa-key", encrypted)).isEqualTo("hybrid-value");
                    String sm2Encrypted = service.encryptText("sm2-key", "hybrid-value");
                    assertThat(sm2Encrypted)
                            .startsWith("ihh1.SM2.AES_256_GCM.sm2-key.sm2-v1.");
                    assertThat(service.decryptText("sm2-key", sm2Encrypted)).isEqualTo("hybrid-value");
                });
    }

    @Test
    void invalidHybridConfigurationRejectsStartup() {
        assertStartupFailure(concat(validAsymmetricProperties(), new String[] {
                        "identity-hub.crypto.hybrid.keys.rsa-key.content-algorithm=UNKNOWN_ALG"
                }), CryptoErrors.CONFIG_INVALID.code());
        assertStartupFailure(concat(validAsymmetricProperties(), new String[] {
                        "identity-hub.crypto.hybrid.keys.rsa-key.content-algorithm=bad alg"
                }), CryptoErrors.CONFIG_INVALID.code());
        assertStartupFailure(concat(validAsymmetricProperties(), new String[] {
                        "identity-hub.crypto.hybrid.keys.missing.content-algorithm=AES_256_GCM"
                }), CryptoErrors.CONFIG_INVALID.code());
    }

    @Test
    void backsOffForCustomHybridEncryptionServiceBean() {
        HybridEncryptionService custom = new HybridEncryptionService() {
            @Override
            public String encryptText(String keyName, String plaintext) {
                return "custom-hybrid:" + keyName + ":" + plaintext;
            }

            @Override
            public String decryptText(String keyName, String ciphertext) {
                return ciphertext.substring(("custom-hybrid:" + keyName + ":").length());
            }
        };

        runner.withBean(HybridEncryptionService.class, () -> custom)
                .withPropertyValues(validAsymmetricProperties())
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context.getBean(HybridEncryptionService.class)).isSameAs(custom);
                    assertThat(context.getBean(HybridEncryptionService.class).encryptText("rsa-key", "x"))
                            .isEqualTo("custom-hybrid:rsa-key:x");
                });
    }

    @Test
    void backsOffForCustomAsymmetricEncryptionServiceBean() {
        AsymmetricEncryptionService custom = new AsymmetricEncryptionService() {
            @Override
            public String encryptText(String keyName, String plaintext) {
                return "custom-asym:" + keyName + ":" + plaintext;
            }

            @Override
            public String decryptText(String keyName, String ciphertext) {
                return ciphertext.substring(("custom-asym:" + keyName + ":").length());
            }
        };

        runner.withBean(AsymmetricEncryptionService.class, () -> custom)
                .withPropertyValues(validAsymmetricProperties())
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context.getBean(AsymmetricEncryptionService.class)).isSameAs(custom);
                    assertThat(context.getBean(AsymmetricEncryptionService.class).encryptText("rsa-key", "x"))
                            .isEqualTo("custom-asym:rsa-key:x");
                });
    }

    @Test
    void keepsSymmetricAsymmetricHybridAndSignatureServicesTogether() {
        runner.withPropertyValues(concat(
                        concat(validProperties(), validAsymmetricProperties()), validSignatureProperties()))
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context).hasSingleBean(SymmetricEncryptionService.class);
                    assertThat(context).hasSingleBean(AsymmetricEncryptionService.class);
                    assertThat(context).hasSingleBean(HybridEncryptionService.class);
                    assertThat(context).hasSingleBean(SignatureService.class);

                    SymmetricEncryptionService symmetric = context.getBean(SymmetricEncryptionService.class);
                    String symmetricEnvelope = symmetric.encryptText("dictionary", "value");
                    assertThat(symmetricEnvelope).startsWith("ihc1.AES_256_GCM.dictionary.dict-v1.");
                    assertThat(symmetric.decryptText("dictionary", symmetricEnvelope)).isEqualTo("value");

                    AsymmetricEncryptionService asymmetric = context.getBean(AsymmetricEncryptionService.class);
                    String asymmetricEnvelope = asymmetric.encryptText("rsa-key", "value");
                    assertThat(asymmetricEnvelope).startsWith("iha1.RSA_OAEP_SHA256.rsa-key.rsa-v1.");
                    assertThat(asymmetric.decryptText("rsa-key", asymmetricEnvelope)).isEqualTo("value");

                    HybridEncryptionService hybrid = context.getBean(HybridEncryptionService.class);
                    String hybridEnvelope = hybrid.encryptText("rsa-key", "value");
                    assertThat(hybridEnvelope).startsWith(
                            "ihh1.RSA_OAEP_SHA256.AES_256_GCM.rsa-key.rsa-v1.");
                    assertThat(hybrid.decryptText("rsa-key", hybridEnvelope)).isEqualTo("value");

                    SignatureService signature = context.getBean(SignatureService.class);
                    String signed = signature.signText("rsa-sign-key", "value");
                    assertThat(signed).startsWith("ihs1.RSA_PSS_SHA256.rsa-sign-key.rsa-sign-v1.");
                    signature.verifyText("rsa-sign-key", "value", signed);
                });
    }

    @Test
    void dispatchesRegisteredAdditionalAsymmetricAlgorithm() {
        RsaOaepSha256Algorithm delegate = new RsaOaepSha256Algorithm();
        AsymmetricAlgorithmProvider alternate = new AsymmetricAlgorithmProvider() {
            @Override
            public String algorithmId() {
                return "RSA_ALT";
            }

            @Override
            public AsymmetricKeyPair parseKeyPair(byte[] privateKeyDer, byte[] publicKeyDer) {
                return delegate.parseKeyPair(privateKeyDer, publicKeyDer);
            }

            @Override
            public byte[] encrypt(AsymmetricKeyPair keyPair, byte[] plaintext, byte[] headerBytes) {
                return delegate.encrypt(keyPair, plaintext, headerBytes);
            }

            @Override
            public byte[] decrypt(AsymmetricKeyPair keyPair, byte[] ciphertext, byte[] headerBytes) {
                return delegate.decrypt(keyPair, ciphertext, headerBytes);
            }
        };

        runner.withBean(AsymmetricAlgorithmProvider.class, () -> alternate)
                .withPropertyValues(
                        "identity-hub.crypto.asymmetric.keys.alt-key.algorithm=RSA_ALT",
                        "identity-hub.crypto.asymmetric.keys.alt-key.active-key-id=alt-v1",
                        "identity-hub.crypto.asymmetric.keys.alt-key.required=true",
                        "identity-hub.crypto.asymmetric.keys.alt-key.materials.alt-v1.private-key="
                                + RSA_V1.privateKey(),
                        "identity-hub.crypto.asymmetric.keys.alt-key.materials.alt-v1.public-key="
                                + RSA_V1.publicKey())
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context.getBeansOfType(AsymmetricAlgorithmProvider.class)).hasSize(3);
                    AsymmetricEncryptionService service = context.getBean(AsymmetricEncryptionService.class);
                    String envelope = service.encryptText("alt-key", "hello");
                    assertThat(envelope).startsWith("iha1.RSA_ALT.alt-key.alt-v1.");
                    assertThat(service.decryptText("alt-key", envelope)).isEqualTo("hello");
                });
    }

    @Test
    void registersDefaultSignatureServiceWithProviders() {
        runner.withPropertyValues(validSignatureProperties())
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context).hasSingleBean(SignatureService.class);
                    assertThat(context).hasSingleBean(RsaPssSha256SignatureAlgorithm.class);
                    assertThat(context).hasSingleBean(Sm2Sm3SignatureAlgorithm.class);
                    Map<String, SignatureAlgorithmProvider> providers =
                            context.getBeansOfType(SignatureAlgorithmProvider.class);
                    assertThat(providers.values())
                            .extracting(SignatureAlgorithmProvider::algorithmId)
                            .containsExactlyInAnyOrder("RSA_PSS_SHA256", "SM2_SM3");

                    SignatureService service = context.getBean(SignatureService.class);
                    String rsaSigned = service.signText("rsa-sign-key", "value");
                    assertThat(rsaSigned).startsWith("ihs1.RSA_PSS_SHA256.rsa-sign-key.rsa-sign-v1.");
                    service.verifyText("rsa-sign-key", "value", rsaSigned);
                    String sm2Signed = service.signText("sm2-sign-key", "value");
                    assertThat(sm2Signed).startsWith("ihs1.SM2_SM3.sm2-sign-key.sm2-sign-v1.");
                    service.verifyText("sm2-sign-key", "value", sm2Signed);
                });
    }

    @Test
    void requiredSignatureKeyInvalidOrMissingRejectsStartup() {
        assertStartupFailure(new String[] {
                        "identity-hub.crypto.signature.keys.rsa-sign-key.algorithm=RSA_PSS_SHA256",
                        "identity-hub.crypto.signature.keys.rsa-sign-key.active-key-id=rsa-sign-v1",
                        "identity-hub.crypto.signature.keys.rsa-sign-key.required=true",
                        "identity-hub.crypto.signature.keys.rsa-sign-key.materials.rsa-sign-v1.private-key="
                                + RSA_V1.privateKey(),
                        "identity-hub.crypto.signature.keys.rsa-sign-key.materials.rsa-sign-v1.public-key="
                                + RSA_V2.publicKey()
                }, CryptoErrors.KEY_INVALID.code());
        assertStartupFailure(new String[] {
                        "identity-hub.crypto.signature.keys.sm2-sign-key.algorithm=SM2_SM3",
                        "identity-hub.crypto.signature.keys.sm2-sign-key.active-key-id=sm2-sign-v1",
                        "identity-hub.crypto.signature.keys.sm2-sign-key.required=true"
                }, CryptoErrors.KEY_UNAVAILABLE.code());
        assertStartupFailure(new String[] {
                        "identity-hub.crypto.signature.keys.rsa-sign-key.algorithm=RSA_PSS_SHA256",
                        "identity-hub.crypto.signature.keys.rsa-sign-key.active-key-id=rsa-sign-v1",
                        "identity-hub.crypto.signature.keys.rsa-sign-key.required=true",
                        "identity-hub.crypto.signature.keys.rsa-sign-key.materials.rsa-sign-v1.public-key="
                                + RSA_V2.publicKey()
                }, CryptoErrors.KEY_UNAVAILABLE.code());
    }

    @Test
    void optionalAndPublicOnlySignatureKeysStartAndFailOnUse() {
        runner.withPropertyValues(
                        "identity-hub.crypto.signature.keys.optional.algorithm=RSA_PSS_SHA256",
                        "identity-hub.crypto.signature.keys.optional.active-key-id=rsa-v1",
                        "identity-hub.crypto.signature.keys.optional.required=false",
                        "identity-hub.crypto.signature.keys.verify-only.algorithm=RSA_PSS_SHA256",
                        "identity-hub.crypto.signature.keys.verify-only.required=true",
                        "identity-hub.crypto.signature.keys.verify-only.materials.rsa-v1.public-key="
                                + RSA_V2.publicKey())
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    SignatureService service = context.getBean(SignatureService.class);
                    assertThatThrownBy(() -> service.signText("optional", "value"))
                            .isInstanceOf(CryptoException.class)
                            .extracting(e -> ((CryptoException) e).getCode())
                            .isEqualTo(CryptoErrors.KEY_UNAVAILABLE.code());
                    assertThatThrownBy(() -> service.signText("verify-only", "value"))
                            .isInstanceOf(CryptoException.class)
                            .extracting(e -> ((CryptoException) e).getCode())
                            .isEqualTo(CryptoErrors.KEY_UNAVAILABLE.code());

                    SignatureService localSigner = localRsaSigner("verify-only", "rsa-v1",
                            RSA_V2.privateKey(), RSA_V2.publicKey());
                    String signed = localSigner.signText("verify-only", "value");
                    service.verifyText("verify-only", "value", signed);
                    assertThatThrownBy(() -> service.verifyText("verify-only", "tampered", signed))
                            .isInstanceOf(CryptoException.class)
                            .extracting(e -> ((CryptoException) e).getCode())
                            .isEqualTo(CryptoErrors.SIGNATURE_INVALID.code());
                });
    }

    @Test
    void backsOffForCustomSignatureServiceBean() {
        SignatureService custom = new SignatureService() {
            @Override
            public String signText(String keyName, String plaintext) {
                return "custom-sign:" + keyName + ":" + plaintext;
            }

            @Override
            public void verifyText(String keyName, String plaintext, String signature) {
            }
        };

        runner.withBean(SignatureService.class, () -> custom)
                .withPropertyValues(validSignatureProperties())
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context.getBean(SignatureService.class)).isSameAs(custom);
                    assertThat(context.getBean(SignatureService.class).signText("rsa-sign-key", "x"))
                            .isEqualTo("custom-sign:rsa-sign-key:x");
                });
    }

    @Test
    void dispatchesRegisteredAdditionalSignatureAlgorithm() {
        RsaPssSha256SignatureAlgorithm delegate = new RsaPssSha256SignatureAlgorithm();
        SignatureAlgorithmProvider alternate = new SignatureAlgorithmProvider() {
            @Override
            public String algorithmId() {
                return "RSA_SIG_ALT";
            }

            @Override
            public SignatureKeyMaterial parseKeyMaterial(byte[] privateKeyDer, byte[] publicKeyDer) {
                return delegate.parseKeyMaterial(privateKeyDer, publicKeyDer);
            }

            @Override
            public byte[] sign(SignatureKeyMaterial keyMaterial, byte[] signedBytes) {
                return delegate.sign(keyMaterial, signedBytes);
            }

            @Override
            public void verify(SignatureKeyMaterial keyMaterial, byte[] signedBytes, byte[] signature) {
                delegate.verify(keyMaterial, signedBytes, signature);
            }
        };

        runner.withBean(SignatureAlgorithmProvider.class, () -> alternate)
                .withPropertyValues(
                        "identity-hub.crypto.signature.keys.alt-sign-key.algorithm=RSA_SIG_ALT",
                        "identity-hub.crypto.signature.keys.alt-sign-key.active-key-id=alt-v1",
                        "identity-hub.crypto.signature.keys.alt-sign-key.required=true",
                        "identity-hub.crypto.signature.keys.alt-sign-key.materials.alt-v1.private-key="
                                + RSA_V2.privateKey(),
                        "identity-hub.crypto.signature.keys.alt-sign-key.materials.alt-v1.public-key="
                                + RSA_V2.publicKey())
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context.getBeansOfType(SignatureAlgorithmProvider.class)).hasSize(3);
                    SignatureService service = context.getBean(SignatureService.class);
                    String envelope = service.signText("alt-sign-key", "hello");
                    assertThat(envelope).startsWith("ihs1.RSA_SIG_ALT.alt-sign-key.alt-v1.");
                    service.verifyText("alt-sign-key", "hello", envelope);
                });
    }

    private SignatureService localRsaSigner(String keyName, String keyId,
                                           String privateKey, String publicKey) {
        SignatureKeyProperties.KeyMaterial keyMaterial = new SignatureKeyProperties.KeyMaterial();
        keyMaterial.setPrivateKey(privateKey);
        keyMaterial.setPublicKey(publicKey);
        SignatureKeyProperties.KeyDefinition definition = new SignatureKeyProperties.KeyDefinition();
        definition.setAlgorithm("RSA_PSS_SHA256");
        definition.setActiveKeyId(keyId);
        definition.setRequired(true);
        definition.setMaterials(Map.of(keyId, keyMaterial));
        SignatureKeyProperties properties = new SignatureKeyProperties();
        properties.setKeys(Map.of(keyName, definition));
        SignatureAlgorithmRegistry registry = new SignatureAlgorithmRegistry(
                List.of(new RsaPssSha256SignatureAlgorithm()));
        return new DefaultSignatureService(new SignatureKeyRing(properties, registry), registry);
    }

    private String[] validSignatureProperties() {
        return new String[] {
                "identity-hub.crypto.signature.keys.rsa-sign-key.algorithm=RSA_PSS_SHA256",
                "identity-hub.crypto.signature.keys.rsa-sign-key.active-key-id=rsa-sign-v1",
                "identity-hub.crypto.signature.keys.rsa-sign-key.required=true",
                "identity-hub.crypto.signature.keys.rsa-sign-key.materials.rsa-sign-v1.private-key="
                        + RSA_V2.privateKey(),
                "identity-hub.crypto.signature.keys.rsa-sign-key.materials.rsa-sign-v1.public-key="
                        + RSA_V2.publicKey(),
                "identity-hub.crypto.signature.keys.sm2-sign-key.algorithm=SM2_SM3",
                "identity-hub.crypto.signature.keys.sm2-sign-key.active-key-id=sm2-sign-v1",
                "identity-hub.crypto.signature.keys.sm2-sign-key.required=true",
                "identity-hub.crypto.signature.keys.sm2-sign-key.materials.sm2-sign-v1.private-key="
                        + SM2_V2.privateKey(),
                "identity-hub.crypto.signature.keys.sm2-sign-key.materials.sm2-sign-v1.public-key="
                        + SM2_V2.publicKey()
        };
    }

    private String[] validAsymmetricProperties() {
        return new String[] {
                "identity-hub.crypto.asymmetric.keys.rsa-key.algorithm=RSA_OAEP_SHA256",
                "identity-hub.crypto.asymmetric.keys.rsa-key.active-key-id=rsa-v1",
                "identity-hub.crypto.asymmetric.keys.rsa-key.required=true",
                "identity-hub.crypto.asymmetric.keys.rsa-key.materials.rsa-v1.private-key=" + RSA_V1.privateKey(),
                "identity-hub.crypto.asymmetric.keys.rsa-key.materials.rsa-v1.public-key=" + RSA_V1.publicKey(),
                "identity-hub.crypto.asymmetric.keys.sm2-key.algorithm=SM2",
                "identity-hub.crypto.asymmetric.keys.sm2-key.active-key-id=sm2-v1",
                "identity-hub.crypto.asymmetric.keys.sm2-key.required=true",
                "identity-hub.crypto.asymmetric.keys.sm2-key.materials.sm2-v1.private-key=" + SM2_V1.privateKey(),
                "identity-hub.crypto.asymmetric.keys.sm2-key.materials.sm2-v1.public-key=" + SM2_V1.publicKey()
        };
    }

    private String[] concat(String[] first, String[] second) {
        String[] result = new String[first.length + second.length];
        System.arraycopy(first, 0, result, 0, first.length);
        System.arraycopy(second, 0, result, first.length, second.length);
        return result;
    }

    private static GeneratedKey rsaKey() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair keyPair = generator.generateKeyPair();
            return new GeneratedKey(base64Bytes(keyPair.getPrivate().getEncoded()),
                    base64Bytes(keyPair.getPublic().getEncoded()));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static GeneratedKey sm2Key() {
        try {
            X9ECParameters parameters = GMNamedCurves.getByName("sm2p256v1");
            ECDomainParameters domain = new ECDomainParameters(parameters);
            ECKeyPairGenerator generator = new ECKeyPairGenerator();
            generator.init(new ECKeyGenerationParameters(domain, new SecureRandom()));
            AsymmetricCipherKeyPair keyPair = generator.generateKeyPair();
            byte[] privateDer = PrivateKeyInfoFactory.createPrivateKeyInfo(keyPair.getPrivate()).getEncoded();
            byte[] publicDer = SubjectPublicKeyInfoFactory
                    .createSubjectPublicKeyInfo(keyPair.getPublic()).getEncoded();
            return new GeneratedKey(base64Bytes(privateDer), base64Bytes(publicDer));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String base64Bytes(byte[] raw) {
        return Base64.getEncoder().encodeToString(raw);
    }

    private void assertAlgorithmRoundTrip(SymmetricEncryptionService service, String keyName, String prefix) {
        String encrypted = service.encryptText(keyName, "hello");
        assertThat(encrypted).startsWith(prefix);
        assertThat(service.decryptText(keyName, encrypted)).isEqualTo("hello");
    }

    private String[] validProperties() {
        return new String[] {
                "identity-hub.crypto.symmetric.keys.dictionary.algorithm=AES_256_GCM",
                "identity-hub.crypto.symmetric.keys.dictionary.active-key-id=dict-v1",
                "identity-hub.crypto.symmetric.keys.dictionary.required=false",
                "identity-hub.crypto.symmetric.keys.dictionary.materials.dict-v1=" + KEY_DICT,
                "identity-hub.crypto.symmetric.keys.sp-code.algorithm=AES_256_GCM",
                "identity-hub.crypto.symmetric.keys.sp-code.active-key-id=spcode-v1",
                "identity-hub.crypto.symmetric.keys.sp-code.required=true",
                "identity-hub.crypto.symmetric.keys.sp-code.materials.spcode-v1=" + KEY_SP_CODE
        };
    }

    private void assertStartupFailure(String[] properties, String expectedCode) {
        runner.withPropertyValues(properties).run(context -> {
            assertThat(context.getStartupFailure()).isNotNull();
            CryptoException cryptoException = findCryptoException(context.getStartupFailure());
            assertThat(cryptoException).isNotNull();
            assertThat(cryptoException.getCode()).isEqualTo(expectedCode);
        });
    }

    private CryptoException findCryptoException(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof CryptoException cryptoException) {
                return cryptoException;
            }
            current = current.getCause();
        }
        return null;
    }

    private static String key(String raw) {
        return base64Bytes(raw.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 测试用 Base64 编码密钥对材料。
     *
     * @param privateKey PKCS#8 DER 私钥 Base64 文本
     * @param publicKey  X.509 SPKI DER 公钥 Base64 文本
     * @author kewen
     * @since 2026-12-31
     */
    private record GeneratedKey(String privateKey, String publicKey) {
    }
}
