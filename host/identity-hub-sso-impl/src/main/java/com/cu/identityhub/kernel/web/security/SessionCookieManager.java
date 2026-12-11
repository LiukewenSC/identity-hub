package com.cu.identityhub.kernel.web.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Service;

/**
 * 会话 cookie 管理器：负责登录会话 cookie 与 CSRF 令牌 cookie 的写入、读取与清理。
 * 会话 cookie 为 HttpOnly、路径 /、会话级（maxAge=-1）；CSRF cookie 需被前端读取，故不设 HttpOnly。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Service
public class SessionCookieManager {

    /** 登录会话 cookie 名。 */
    private static final String SESSION_COOKIE_NAME = "idaas_login_session";

    /** CSRF 令牌 cookie 名。 */
    private static final String CSRF_COOKIE_NAME = "idaas_csrf_token";

    /** 写入登录会话 cookie（HttpOnly，会话级）。 */
    public void writeSessionCookie(HttpServletResponse response, String sessionId) {
        Cookie cookie = new Cookie(SESSION_COOKIE_NAME, sessionId);
        cookie.setHttpOnly(true);
        cookie.setPath("/");
        cookie.setMaxAge(-1);
        response.addCookie(cookie);
    }

    /** 读取登录会话 ID；cookie 缺失或为空返回 null。 */
    public String readSessionId(HttpServletRequest request) {
        return readCookieValue(request, SESSION_COOKIE_NAME);
    }

    /** 清空登录会话 cookie（maxAge=0）。 */
    public void clearSessionCookie(HttpServletResponse response) {
        Cookie cookie = new Cookie(SESSION_COOKIE_NAME, "");
        cookie.setHttpOnly(true);
        cookie.setPath("/");
        cookie.setMaxAge(0);
        response.addCookie(cookie);
    }

    /** 写入 CSRF 令牌 cookie；不设 HttpOnly，供前端读取后放入请求头。 */
    public void writeCsrfCookie(HttpServletResponse response, String token) {
        Cookie cookie = new Cookie(CSRF_COOKIE_NAME, token);
        cookie.setHttpOnly(false);
        cookie.setPath("/");
        cookie.setMaxAge(-1);
        response.addCookie(cookie);
    }

    /** 读取 CSRF 令牌；cookie 缺失或为空返回 null。 */
    public String readCsrfToken(HttpServletRequest request) {
        return readCookieValue(request, CSRF_COOKIE_NAME);
    }

    /** 清理登录会话与 CSRF 两个 cookie（登出时使用）。 */
    public void clearAllCookies(HttpServletResponse response) {
        clearSessionCookie(response);
        Cookie csrfCookie = new Cookie(CSRF_COOKIE_NAME, "");
        csrfCookie.setHttpOnly(false);
        csrfCookie.setPath("/");
        csrfCookie.setMaxAge(0);
        response.addCookie(csrfCookie);
    }

    /** 按名称读取 cookie 值；不存在或值为空白返回 null。 */
    private String readCookieValue(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        // 请求可能包含多个同名 cookie，按 Servlet 提供的顺序返回第一个有效值。
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName())) {
                String value = cookie.getValue();
                if (value != null && !value.isBlank()) {
                    return value;
                }
            }
        }
        return null;
    }
}
