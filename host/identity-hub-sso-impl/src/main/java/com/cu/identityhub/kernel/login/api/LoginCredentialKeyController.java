package com.cu.identityhub.kernel.login.api;

import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.crypto.ActivePublicKey;
import com.cu.identityhub.crypto.AsymmetricPublicKeyService;
import com.cu.identityhub.kernel.login.api.dto.LoginCredentialKeyResp;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 登录凭据公钥端点：公开返回账号密码登录加密所需的 active 公钥与元数据。
 * 只暴露公钥，不返回私钥；密钥缺失或非法时由统一加密错误失败关闭。
 *
 * @author kewen
 * @since 2026-12-31
 */
@RestController
@RequestMapping("/api/open/v2.0/public/login")
public class LoginCredentialKeyController {

    /** 账号密码登录凭据加密使用的逻辑密钥名。 */
    private static final String LOGIN_CREDENTIAL_KEY = "login-credential";

    /** 非对称公钥导出服务。 */
    private final AsymmetricPublicKeyService publicKeyService;

    public LoginCredentialKeyController(AsymmetricPublicKeyService publicKeyService) {
        this.publicKeyService = publicKeyService;
    }

    /**
     * 获取当前 active 版本的登录凭据公钥。
     *
     * @return 公钥与元数据；响应禁止缓存
     */
    @GetMapping("/credential-key")
    public ResponseEntity<ApiResult<LoginCredentialKeyResp>> credentialKey() {
        ActivePublicKey key = publicKeyService.activePublicKey(LOGIN_CREDENTIAL_KEY);
        LoginCredentialKeyResp response = new LoginCredentialKeyResp(
                key.keyName(), key.keyId(), key.algorithm(), key.publicKey());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResult.ok(response));
    }
}
