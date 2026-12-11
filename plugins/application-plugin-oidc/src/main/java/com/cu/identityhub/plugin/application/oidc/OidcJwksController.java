package com.cu.identityhub.plugin.application.oidc;

import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * OIDC JWKS 端点：只发布 id_token 签名公钥。
 *
 * @author kewen
 * @since 2026-12-07
 */
@RestController
public class OidcJwksController {

    /** 签名密钥服务。 */
    private final OidcSigningKeyManager keyManager;

    public OidcJwksController(OidcSigningKeyManager keyManager) {
        this.keyManager = keyManager;
    }

    /** 返回当前 id_token 签名公钥的 JWKS，仅包含公钥参数。 */
    @GetMapping("/application/oidc/jwks")
    public ResponseEntity<Map<String, Object>> jwks() {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(keyManager.publicJwks());
    }
}
