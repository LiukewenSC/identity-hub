package com.cu.identityhub.plugin.application.oidc;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * OIDC Discovery 端点：发布 issuer、授权/token/JWKS/userinfo 端点与能力声明。
 * issuer 从当前请求 base URL 派生，保证与外部 SP 配置精确匹配。
 *
 * @author kewen
 * @since 2026-12-07
 */
@RestController
public class OidcDiscoveryController {

    /**
     * 返回 OpenID Provider 元数据。
     * issuer 从当前请求 base URL 派生，必须与 SP 的 issuer-uri 精确一致。
     */
    @GetMapping("/.well-known/openid-configuration")
    public ResponseEntity<Map<String, Object>> discovery() {
        String issuer = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();

        Map<String, Object> document = new LinkedHashMap<>();
        document.put("issuer", issuer);
        document.put("authorization_endpoint", issuer + "/application/oidc/authorize");
        document.put("token_endpoint", issuer + "/application/oidc/token");
        document.put("jwks_uri", issuer + "/application/oidc/jwks");
        document.put("userinfo_endpoint", issuer + "/application/oidc/userinfo");
        // 登出端点由宿主统一入口承接（/application/{pluginId}/logout），此处只发布地址；
        // 路径形态与 authorize/token 同族，便于 SP 按 discovery 直接跳转。
        document.put("end_session_endpoint", issuer + "/application/oidc/logout");
        document.put("response_types_supported", List.of("code"));
        document.put("grant_types_supported", List.of("authorization_code"));
        document.put("subject_types_supported", List.of("public"));
        document.put("id_token_signing_alg_values_supported", List.of("RS256"));
        document.put("scopes_supported", List.of("openid", "profile", "email"));
        document.put("token_endpoint_auth_methods_supported",
                List.of("client_secret_basic", "client_secret_post"));
        document.put("claims_supported",
                List.of("sub", "employee_no", "dept_code", "dept_codes",
                        "preferred_username", "name", "email", "phone_number"));
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(document);
    }
}
