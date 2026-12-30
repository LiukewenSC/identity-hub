package com.cu.identityhub.kernel.login.service;

import com.cu.identityhub.host.crypto.SymmetricEncryptionService;
import com.cu.identityhub.host.crypto.internal.CryptoAutoConfiguration;
import com.cu.identityhub.kernel.login.domain.SpCodePayload;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 sp_code 迁移到统一加密服务后的信封格式、JSON 往返与篡改失败语义。
 *
 * @author kewen
 * @since 2026-12-30
 */
class SpCodeCipherTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CryptoAutoConfiguration.class));

    @Test
    void encryptsPayloadIntoUnifiedEnvelopeAndDecryptsBack() {
        runner.withPropertyValues(spCodeProperties()).run(context -> {
            SymmetricEncryptionService service = context.getBean(SymmetricEncryptionService.class);
            SpCodeCipher cipher = new SpCodeCipher(service, new ObjectMapper());
            SpCodePayload payload = payload();

            String spCode = cipher.encrypt(payload);

            assertThat(spCode).startsWith("ihc1.AES_256_GCM.sp-code.spcode-v1.");
            assertThat(spCode).doesNotContain("https://sp.example/cb");
            SpCodePayload decrypted = cipher.decrypt(spCode);
            assertThat(decrypted.getSpRedirectUrl()).isEqualTo("https://sp.example/cb");
            assertThat(decrypted.getApplicationPluginInstanceId()).isEqualTo("app-1");
            assertThat(decrypted.getHttpMethod()).isEqualTo("GET");
            assertThat(decrypted.getParameters()).isEmpty();
            assertThat(decrypted.getPostParameters()).isEmpty();
        });
    }

    @Test
    void rejectsTamperedEnvelopeWithFixedSafeMessage() {
        runner.withPropertyValues(spCodeProperties()).run(context -> {
            SymmetricEncryptionService service = context.getBean(SymmetricEncryptionService.class);
            SpCodeCipher cipher = new SpCodeCipher(service, new ObjectMapper());
            String spCode = cipher.encrypt(payload());
            String tampered = spCode.substring(0, spCode.length() - 1)
                    + (spCode.endsWith("A") ? "B" : "A");

            assertThatThrownBy(() -> cipher.decrypt(tampered))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Invalid or tampered spCode");
            assertThatThrownBy(() -> cipher.decrypt("not-an-envelope"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Invalid or tampered spCode");
        });
    }

    private SpCodePayload payload() {
        SpCodePayload payload = new SpCodePayload();
        payload.setSpRedirectUrl("https://sp.example/cb");
        payload.setApplicationPluginInstanceId("app-1");
        payload.setHttpMethod("GET");
        payload.setParameters(List.of());
        payload.setPostParameters(List.of());
        return payload;
    }

    private String[] spCodeProperties() {
        return new String[] {
                "identity-hub.crypto.symmetric.keys.sp-code.algorithm=AES_256_GCM",
                "identity-hub.crypto.symmetric.keys.sp-code.active-key-id=spcode-v1",
                "identity-hub.crypto.symmetric.keys.sp-code.required=true",
                "identity-hub.crypto.symmetric.keys.sp-code.materials.spcode-v1="
                        + "YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk="
        };
    }
}
