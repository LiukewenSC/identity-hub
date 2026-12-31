package com.cu.identityhub.kernel.login.api;

import com.cu.identityhub.crypto.ActivePublicKey;
import com.cu.identityhub.crypto.AsymmetricPublicKeyService;
import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证登录凭据公钥端点的字段响应、禁止缓存与密钥不可用失败关闭。
 *
 * @author kewen
 * @since 2026-12-31
 */
class LoginCredentialKeyControllerTest {

    private final AsymmetricPublicKeyService publicKeyService = mock(AsymmetricPublicKeyService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(
                    new LoginCredentialKeyController(publicKeyService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void returnsActivePublicKeyMetadataWithoutPrivateMaterial() throws Exception {
        when(publicKeyService.activePublicKey("login-credential")).thenReturn(
                new ActivePublicKey("login-credential", "login-v1", "SM2", "cHVibGljLWtleQ=="));

        mvc.perform(get("/api/open/v2.0/public/login/credential-key"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.keyName").value("login-credential"))
                .andExpect(jsonPath("$.data.keyId").value("login-v1"))
                .andExpect(jsonPath("$.data.algorithm").value("SM2"))
                .andExpect(jsonPath("$.data.publicKey").value("cHVibGljLWtleQ=="))
                .andExpect(jsonPath("$.data.privateKey").doesNotExist());
    }

    @Test
    void failsClosedWhenCredentialKeyIsUnavailable() throws Exception {
        when(publicKeyService.activePublicKey("login-credential"))
                .thenThrow(new CryptoException(CryptoErrors.KEY_UNAVAILABLE, "key version is unavailable"));

        mvc.perform(get("/api/open/v2.0/public/login/credential-key"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value(CryptoErrors.KEY_UNAVAILABLE.code()))
                .andExpect(jsonPath("$.data").doesNotExist());
    }
}
