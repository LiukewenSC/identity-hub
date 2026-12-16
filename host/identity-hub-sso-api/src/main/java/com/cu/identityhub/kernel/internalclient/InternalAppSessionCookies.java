package com.cu.identityhub.kernel.internalclient;

import com.cu.identityhub.kernel.web.security.SessionCookieSettings;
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
        write(response, end, sessionId, SessionCookieSettings.defaults());
    }

    /**
     * 以统一安全属性写入指定端的会话 Cookie。
     *
     * @param response HTTP 响应
     * @param end 登录端
     * @param sessionId 会话 ID
     * @param settings Cookie 安全属性（Secure/SameSite）
     */
    public static void write(HttpServletResponse response, InternalAppEnd end, String sessionId,
                             SessionCookieSettings settings) {
        Cookie cookie = new Cookie(end.getCookieName(), sessionId);
        cookie.setHttpOnly(true);
        cookie.setPath("/");
        cookie.setMaxAge(-1);
        effective(settings).applyTo(cookie);
        response.addCookie(cookie);
    }

    /**
     * 清除指定端的会话 Cookie（登出）。
     *
     * @param response HTTP 响应
     * @param end 登录端
     */
    public static void clear(HttpServletResponse response, InternalAppEnd end) {
        clear(response, end, SessionCookieSettings.defaults());
    }

    /**
     * 以与写入时相同的统一安全属性清除指定端的会话 Cookie（登出）：
     * 属性不一致的清理 Cookie 无法匹配删除浏览器中原有的 Cookie。
     *
     * @param response HTTP 响应
     * @param end 登录端
     * @param settings Cookie 安全属性（Secure/SameSite）
     */
    public static void clear(HttpServletResponse response, InternalAppEnd end,
                             SessionCookieSettings settings) {
        Cookie cookie = new Cookie(end.getCookieName(), "");
        cookie.setHttpOnly(true);
        cookie.setPath("/");
        cookie.setMaxAge(0);
        effective(settings).applyTo(cookie);
        response.addCookie(cookie);
    }

    /** 设置为空时回退本地默认，保证未装配环境下工具仍可独立使用。 */
    private static SessionCookieSettings effective(SessionCookieSettings settings) {
        return settings == null ? SessionCookieSettings.defaults() : settings;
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
