package com.cu.identityhub.kernel.web.crypto;

import com.cu.identityhub.crypto.AsymmetricEncryptionService;
import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证注解式请求体解密：标注端点成功解密、未标注端点不受影响、明文/密钥不匹配/篡改/非法 JSON 失败关闭。
 *
 * @author kewen
 * @since 2026-12-31
 */
class DecryptRequestBodyAdviceTest {

    private AsymmetricEncryptionService encryptionService;
    private TestController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        encryptionService = mock(AsymmetricEncryptionService.class);
        controller = new TestController();
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new DecryptRequestBodyAdvice(encryptionService), new GlobalExceptionHandler())
                .build();
    }

    @Test
    void decryptsAnnotatedRequestBodyBeforeBinding() throws Exception {
        when(encryptionService.decryptText("test-key", "iha1.SM2.test-key.v1.cGF5bG9hZA"))
                .thenReturn("{\"name\":\"alice\"}");

        mvc.perform(post("/test/encrypted")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("iha1.SM2.test-key.v1.cGF5bG9hZA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("alice"))
                .andExpect(jsonPath("$.invocations").value(1));
    }

    @Test
    void leavesUnannotatedEndpointUntouched() throws Exception {
        mvc.perform(post("/test/plain")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"bob\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("bob"));

        verify(encryptionService, never()).decryptText("test-key", "{\"name\":\"bob\"}");
    }

    @Test
    void rejectsPlaintextForAnnotatedEndpointWithoutCallingController() throws Exception {
        when(encryptionService.decryptText("test-key", "{\"name\":\"bob\"}"))
                .thenThrow(new CryptoException(CryptoErrors.ENVELOPE_INVALID, "envelope must contain five segments"));

        mvc.perform(post("/test/encrypted")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"bob\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CryptoErrors.ENVELOPE_INVALID.code()))
                .andExpect(jsonPath("$.data").doesNotExist());

        assertThat(controller.invocations()).isZero();
    }

    @Test
    void rejectsEnvelopeKeyNameMismatchWithoutCallingController() throws Exception {
        when(encryptionService.decryptText("test-key", "iha1.SM2.other-key.v1.cGF5bG9hZA"))
                .thenThrow(new CryptoException(CryptoErrors.ENVELOPE_INVALID, "envelope key name does not match"));

        mvc.perform(post("/test/encrypted")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("iha1.SM2.other-key.v1.cGF5bG9hZA"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CryptoErrors.ENVELOPE_INVALID.code()));

        assertThat(controller.invocations()).isZero();
    }

    @Test
    void rejectsTamperedEnvelopeWithoutLeakingContent() throws Exception {
        when(encryptionService.decryptText("test-key", "iha1.SM2.test-key.v1.dGFtcGVyZWQ"))
                .thenThrow(new CryptoException(CryptoErrors.DECRYPT_FAILED, "ciphertext decryption failed"));

        mvc.perform(post("/test/encrypted")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("iha1.SM2.test-key.v1.dGFtcGVyZWQ"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CryptoErrors.DECRYPT_FAILED.code()))
                .andExpect(jsonPath("$.message").value("Ciphertext decryption failed"));

        assertThat(controller.invocations()).isZero();
    }

    @Test
    void rejectsInvalidJsonAfterDecryptionWithoutCallingController() throws Exception {
        when(encryptionService.decryptText("test-key", "iha1.SM2.test-key.v1.cGF5bG9hZA"))
                .thenReturn("not-json");

        mvc.perform(post("/test/encrypted")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("iha1.SM2.test-key.v1.cGF5bG9hZA"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.data").doesNotExist());

        assertThat(controller.invocations()).isZero();
    }

    @RestController
    @RequestMapping("/test")
    static class TestController {

        private final AtomicInteger invocations = new AtomicInteger();

        @PostMapping("/encrypted")
        @DecryptRequestBody(keyName = "test-key")
        public Result encrypted(@RequestBody Payload payload) {
            invocations.incrementAndGet();
            return new Result(payload.name(), invocations.get());
        }

        @PostMapping("/plain")
        public Result plain(@RequestBody Payload payload) {
            invocations.incrementAndGet();
            return new Result(payload.name(), invocations.get());
        }

        int invocations() {
            return invocations.get();
        }
    }

    /**
     * 测试请求载荷。
     *
     * @param name 名称
     * @author kewen
     * @since 2026-12-31
     */
    record Payload(String name) {
    }

    /**
     * 测试响应载荷。
     *
     * @param name        名称
     * @param invocations 调用次数
     * @author kewen
     * @since 2026-12-31
     */
    record Result(String name, int invocations) {
    }
}
