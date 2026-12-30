package com.cu.identityhub.host.crypto.internal;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import com.cu.identityhub.host.crypto.SymmetricEncryptionService;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.SymmetricAlgorithmProvider;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.SymmetricAlgorithmRegistry;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.aes.Aes128GcmAlgorithm;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.aes.AesGcmAlgorithm;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.chacha.ChaCha20Poly1305Algorithm;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.sm4.Sm4GcmAlgorithm;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.nio.charset.StandardCharsets;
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
        return Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }
}
