package com.example.logindemo.service.impl;

import com.example.logindemo.model.LoginState;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/**
 * 登录态浏览器绑定服务：使用 HttpOnly Cookie 与服务端哈希绑定发起浏览器。
 *
 * @author kewen
 * @since 2026-12-05
 */
@Service
public class LoginStateBindingService {

    /** 登录态绑定 Cookie 名称。 */
    private static final String COOKIE_NAME = "idaas_login_flow";

    /** 生成不可预测的绑定令牌。 */
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /** JDBC 客户端，直接操作登录态绑定表。 */
    private final JdbcClient jdbcClient;

    public LoginStateBindingService(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 为登录态生成绑定令牌，保存 SHA-256 哈希并下发 HttpOnly Cookie。 */
    public void bind(LoginState loginState, HttpServletResponse response) {
        byte[] tokenBytes = new byte[32];
        SECURE_RANDOM.nextBytes(tokenBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        long now = Instant.now().getEpochSecond();
        jdbcClient.sql("""
                INSERT INTO login_state_binding
                    (login_state_id, binding_token_hash, created_at, expires_at)
                VALUES (:loginStateId, :tokenHash, :createdAt, :expiresAt)
                """)
                .param("loginStateId", loginState.getLoginStateId())
                .param("tokenHash", hash(token))
                .param("createdAt", now)
                .param("expiresAt", loginState.getExpiresAt())
                .update();
        writeCookie(response, token, -1);
    }

    /** 校验请求 Cookie 是否对应当前登录态且绑定尚未过期。 */
    public boolean verify(LoginState loginState, HttpServletRequest request) {
        String token = readCookie(request);
        if (token == null) {
            return false;
        }
        long now = Instant.now().getEpochSecond();
        return jdbcClient.sql("""
                SELECT COUNT(*) FROM login_state_binding
                WHERE login_state_id = :loginStateId
                  AND binding_token_hash = :tokenHash
                  AND expires_at > :now
                """)
                .param("loginStateId", loginState.getLoginStateId())
                .param("tokenHash", hash(token))
                .param("now", now)
                .query(Integer.class)
                .single() == 1;
    }

    /** 清除登录态绑定 Cookie。 */
    public void clear(HttpServletResponse response) {
        writeCookie(response, "", 0);
    }

    /** 写入带 SameSite=Lax 的 HttpOnly 绑定 Cookie。 */
    private void writeCookie(HttpServletResponse response, String value, int maxAge) {
        Cookie cookie = new Cookie(COOKIE_NAME, value);
        cookie.setHttpOnly(true);
        cookie.setPath("/");
        cookie.setMaxAge(maxAge);
        cookie.setAttribute("SameSite", "Lax");
        response.addCookie(cookie);
    }

    /** 从请求中读取首个非空绑定 Cookie。 */
    private String readCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (COOKIE_NAME.equals(cookie.getName()) && cookie.getValue() != null
                    && !cookie.getValue().isBlank()) {
                return cookie.getValue();
            }
        }
        return null;
    }

    /** 计算绑定令牌的 SHA-256 十六进制摘要，数据库不保存原始令牌。 */
    private String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.US_ASCII));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
