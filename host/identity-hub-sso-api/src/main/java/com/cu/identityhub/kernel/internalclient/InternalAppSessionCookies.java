package com.cu.identityhub.kernel.internalclient;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 端内会话 Cookie 工具：两端各自独立 Cookie 名，均为 HttpOnly、路径根、浏览器会话级，与 IdP 会话 Cookie 并存不冲突。
 *
 * @author kewen
 * @since 2026-12-11
 */
public final class InternalAppSessionCookies {

    private InternalAppSessionCookies() {
    }

    /**
     * 写入指定端的会话 Cookie。
     *
     * @param response HTTP 响应
     * @param end 登录端
     * @param sessionId 会话 ID
     */
    public static void write(HttpServletResponse response, InternalAppEnd end, String sessionId) {
        Cookie cookie = new Cookie(end.getCookieName(), sessionId);
        cookie.setHttpOnly(true);
        cookie.setPath("/");
        cookie.setMaxAge(-1);
        response.addCookie(cookie);
    }

    /**
     * 清除指定端的会话 Cookie（登出）。
     *
     * @param response HTTP 响应
     * @param end 登录端
     */
    public static void clear(HttpServletResponse response, InternalAppEnd end) {
        Cookie cookie = new Cookie(end.getCookieName(), "");
        cookie.setHttpOnly(true);
        cookie.setPath("/");
        cookie.setMaxAge(0);
        response.addCookie(cookie);
    }

    /**
     * 读取指定端的会话 ID。
     *
     * @param request HTTP 请求
     * @param end 登录端
     * @return 会话 ID；缺失或为空时返回 null
     */
    public static String read(HttpServletRequest request, InternalAppEnd end) {
        if (request.getCookies() == null) {
            return null;
        }
        for (Cookie cookie : request.getCookies()) {
            if (end.getCookieName().equals(cookie.getName())
                    && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
