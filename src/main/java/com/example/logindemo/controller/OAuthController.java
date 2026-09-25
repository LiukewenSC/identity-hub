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

@RestController
public class OAuthController {

    private final OAuthService oAuthService;

    public OAuthController(OAuthService oAuthService) {
        this.oAuthService = oAuthService;
    }

    @PostMapping("/oauth/token")
    public ResponseEntity<?> token(HttpServletRequest request) {
        // Support both query params and form body
        String grantType = request.getParameter("grant_type");
        String code = request.getParameter("code");
        String clientId = request.getParameter("client_id");
        String clientSecret = request.getParameter("client_secret");
        String redirectUri = request.getParameter("redirect_uri");

        // Also check Authorization header for Basic auth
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
                // ignore malformed Basic auth
            }
        }

        try {
            Map<String, Object> result = oAuthService.exchangeToken(grantType, code, clientId, clientSecret, redirectUri);
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(result);
        } catch (BusinessException e) {
            Map<String, String> error = new LinkedHashMap<>();
            error.put("error", e.getCode());
            error.put("error_description", e.getMessage());
            return ResponseEntity.badRequest()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(error);
        }
    }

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
