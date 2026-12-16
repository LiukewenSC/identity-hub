package com.cu.identityhub.plugin.application.oidc;

import com.cu.identityhub.plugin.application.oauth2.support.OAuth2EndpointException;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2RequestParameters;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * OIDC token 端点：返回 access token 与 RS256 id_token。
 *
 * @author kewen
 * @since 2026-12-07
 */
@RestController
public class OidcTokenController {

    /** OIDC token 服务。 */
    private final OidcTokenService tokenService;

    public OidcTokenController(OidcTokenService tokenService) {
        this.tokenService = tokenService;
    }

    /**
     * 使用 authorization_code 兑换 access token 与 id_token。
     * 失败按 OAuth2 标准返回 error/error_description。
     */
    @PostMapping("/application/oidc/token")
    public ResponseEntity<?> token(HttpServletRequest request,
                                   @RequestHeader(value = "Authorization", required = false) String authorizationHeader) {
        try {
            String issuer = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
            OidcTokenService.TokenResult result = tokenService.exchange(
                    OidcApplicationPlugin.PLUGIN_ID,
                    OAuth2RequestParameters.from(request),
                    authorizationHeader,
                    issuer);

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("access_token", result.accessToken());
            body.put("token_type", "Bearer");
            body.put("expires_in", result.expiresIn());
            // 回带已授予 scope（非空才带），与授权码绑定的实际授权范围一致。
            if (result.scope() != null && !result.scope().isBlank()) {
                body.put("scope", result.scope());
            }
            body.put("id_token", result.idToken());
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body);
        } catch (OAuth2EndpointException e) {
            return error(e);
        }
    }

    /** 把契约异常转换为 OAuth2 标准错误体，不回显授权码、nonce 或密钥。 */
    private ResponseEntity<Map<String, String>> error(OAuth2EndpointException exception) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("error", exception.getError());
        body.put("error_description", exception.getMessage());
        return ResponseEntity.status(exception.getStatus())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body);
    }
}
