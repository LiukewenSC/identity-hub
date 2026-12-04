package com.example.logindemo.controller;

import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.service.OAuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * OAuth2 / OIDC 端点：token 交换与 userinfo 查询。
 * 参数同时支持 query 与 form 形式，客户端凭据也支持 Basic 认证头。
 *
 * @author kewen
 * @since 2026-09-25
 */
@RestController
public class OAuthController {

    /** OAuth2 端点服务。 */
    private final OAuthService oAuthService;

    public OAuthController(OAuthService oAuthService) {
        this.oAuthService = oAuthService;
    }

    /** authorization_code 换 token：失败按 OAuth2 约定返回 400 与 error/error_description。 */
    @PostMapping("/oauth/token")
    public ResponseEntity<?> token(HttpServletRequest request) {
        // Servlet 参数 API 同时读取 query 与 application/x-www-form-urlencoded 表单。
        String grantType = request.getParameter("grant_type");
        String code = request.getParameter("code");
        String clientId = request.getParameter("client_id");
        String clientSecret = request.getParameter("client_secret");
        String redirectUri = request.getParameter("redirect_uri");

        // Basic 认证只补充缺失的 client_id/client_secret，不覆盖请求参数中已提供的值。
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Basic ")) {
            try {
                String decoded = new String(Base64.getDecoder().decode(authHeader.substring(6)),
                        StandardCharsets.UTF_8);
                String[] parts = decoded.split(":", 2);
                if (parts.length == 2) {
                    if (clientId == null) {
                        clientId = parts[0];
                    }
                    if (clientSecret == null) {
                        clientSecret = parts[1];
                    }
                }
            } catch (Exception e) {
                // Basic 头格式错误时忽略它，后续按缺失客户端凭据走统一错误响应。
                // 忽略格式错误的 Basic 认证
            }
        }

        try {
            Map<String, Object> result = oAuthService.exchangeToken(grantType, code, clientId, clientSecret, redirectUri);
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(result);
        } catch (BusinessException e) {
            // token 端点遵循 OAuth2 错误格式，不能套用登录接口的 ApiResult。
            Map<String, String> error = new LinkedHashMap<>();
            error.put("error", e.getCode());
            error.put("error_description", e.getMessage());
            return ResponseEntity.badRequest()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(error);
        }
    }

    /** 用 Bearer token 查询用户声明；缺失或无效时返回 401 与 OAuth2 错误体。 */
    @GetMapping("/oidc/userinfo")
    public ResponseEntity<?> userinfo(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            Map<String, String> error = new LinkedHashMap<>();
            error.put("error", "invalid_token");
            error.put("error_description", "Missing or invalid Bearer token");
            return ResponseEntity.status(401)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(error);
        }

        String accessToken = authHeader.substring(7).trim();
        try {
            // 服务层同时校验 token 的存在性、过期时间与对应用户。
            Map<String, Object> claims = oAuthService.getUserInfo(accessToken);
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(claims);
        } catch (BusinessException e) {
            Map<String, String> error = new LinkedHashMap<>();
            error.put("error", e.getCode());
            error.put("error_description", e.getMessage());
            return ResponseEntity.status(401)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(error);
        }
    }
}
