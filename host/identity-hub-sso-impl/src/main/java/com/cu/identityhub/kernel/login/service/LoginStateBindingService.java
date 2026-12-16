package com.cu.identityhub.kernel.login.service;

import com.cu.identityhub.kernel.login.domain.LoginState;
import com.cu.identityhub.kernel.login.store.LoginBindingStore;
import com.cu.identityhub.kernel.web.security.SessionCookieSettings;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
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

    /** 绑定哈希缓存。 */
    private final LoginBindingStore bindingStore;

    /** Cookie 安全属性（与会话 Cookie 共用同一配置出口）。 */
    private final SessionCookieSettings cookieSettings;

    /**
     * 构造绑定服务（本地默认 Cookie 设置，供独立单元测试装配）。
     *
     * @param bindingStore 绑定哈希缓存
     */
    public LoginStateBindingService(LoginBindingStore bindingStore) {
        this(bindingStore, SessionCookieSettings.defaults());
    }

    /**
     * 构造绑定服务。
     *
     * @param bindingStore   绑定哈希缓存
     * @param cookieSettings Cookie 安全属性
     */
    @Autowired
    public LoginStateBindingService(LoginBindingStore bindingStore,
                                    SessionCookieSettings cookieSettings) {
        this.bindingStore = bindingStore;
        this.cookieSettings = cookieSettings == null
                ? SessionCookieSettings.defaults() : cookieSettings;
    }

    /**
     * 为登录态生成绑定令牌，保存 SHA-256 哈希并下发 HttpOnly Cookie。
     *
     * @param loginState 登录态
     * @param response HTTP 响应
     */
    public void bind(LoginState loginState, HttpServletResponse response) {
        byte[] tokenBytes = new byte[32];
        SECURE_RANDOM.nextBytes(tokenBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        bindingStore.save(loginState.getLoginStateId(), hash(token), loginState.getExpiresAt());
        writeCookie(response, token, -1);
    }

    /**
     * 校验请求 Cookie 是否对应当前登录态且绑定尚未过期。
     *
     * @param loginState 登录态
     * @param request HTTP 请求
     * @return 匹配且未过期返回 true
     */
    public boolean verify(LoginState loginState, HttpServletRequest request) {
        String token = readCookie(request);
        if (token == null) {
            return false;
        }
        return bindingStore.matches(loginState.getLoginStateId(), hash(token));
    }

    /**
     * 清除绑定 Cookie，并删除对应的绑定哈希。
     *
     * @param loginState 登录态
     * @param response HTTP 响应
     */
    public void clear(LoginState loginState, HttpServletResponse response) {
        bindingStore.delete(loginState.getLoginStateId());
        clear(response);
    }

    /**
     * 清除绑定 Cookie。
     *
     * @param response HTTP 响应
     */
    public void clear(HttpServletResponse response) {
        writeCookie(response, "", 0);
    }

    /** 写入 HttpOnly 绑定 Cookie，安全属性走统一出口（写入与清理共用同一方法）。 */
    private void writeCookie(HttpServletResponse response, String value, int maxAge) {
        Cookie cookie = new Cookie(COOKIE_NAME, value);
        cookie.setHttpOnly(true);
        cookie.setPath("/");
        cookie.setMaxAge(maxAge);
        cookieSettings.applyTo(cookie);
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

    /** 计算绑定令牌的 SHA-256 十六进制摘要，缓存不保存原始令牌。 */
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
