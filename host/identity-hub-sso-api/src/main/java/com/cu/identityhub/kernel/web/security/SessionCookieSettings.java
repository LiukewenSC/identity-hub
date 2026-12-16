package com.cu.identityhub.kernel.web.security;

import jakarta.servlet.http.Cookie;
import java.util.Locale;

/**
 * 会话类 Cookie 的统一安全属性（Secure 与 SameSite）：SSO 会话/CSRF、内部应用会话与
 * 登录流绑定三处写入方共用同一出口（含清理路径），避免任一处漏设属性形成旁路。
 * 类型放在契约模块是因为内部应用 Cookie 工具与两端 Web 模块都只依赖本模块；
 * 配置值本身由宿主的 AppProperties 提供并在装配时转换为本类型。
 *
 * @param secure   是否设置 Secure（仅 HTTPS 请求携带）；本地 HTTP 开发默认关闭
 * @param sameSite SameSite 属性值，规范化为 Lax/Strict/None 之一，缺省为 Lax
 * @author kewen
 * @since 2026-12-16
 */
public record SessionCookieSettings(boolean secure, String sameSite) {

    /** 默认同站策略：跨站顶级导航携带、跨站子资源不携带，不破坏协议达与同源确认提交。 */
    private static final String DEFAULT_SAME_SITE = "Lax";

    /**
     * 紧凑构造器：规范化 SameSite，非法值直接拒绝，避免写出浏览器静默丢弃的 Cookie。
     *
     * @param secure   是否设置 Secure
     * @param sameSite SameSite 原始值，空白按 Lax 处理
     */
    public SessionCookieSettings {
        sameSite = normalizeSameSite(sameSite);
    }

    /**
     * 本地开发默认设置：不设 Secure、SameSite=Lax。
     *
     * @return 默认设置
     */
    public static SessionCookieSettings defaults() {
        return new SessionCookieSettings(false, DEFAULT_SAME_SITE);
    }

    /**
     * 把安全属性应用到 Cookie 上；写入与清理路径必须共用本方法，清理 Cookie 的属性
     * 与写入时不一致会导致浏览器不匹配删除目标而残留旧会话 Cookie。
     *
     * @param cookie 目标 Cookie（就地修改）
     * @return 同一个 Cookie，便于链式构造
     */
    public Cookie applyTo(Cookie cookie) {
        cookie.setSecure(secure);
        cookie.setAttribute("SameSite", sameSite);
        return cookie;
    }

    /**
     * 规范化 SameSite 值：大小写不敏感地映射到 Lax/Strict/None 标准写法。
     *
     * @param value 原始配置值
     * @return 规范化后的 SameSite 值
     * @throws IllegalArgumentException 值不在允许集合内时抛出
     */
    private static String normalizeSameSite(String value) {
        if (value == null || value.isBlank()) {
            return DEFAULT_SAME_SITE;
        }
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "lax" -> "Lax";
            case "strict" -> "Strict";
            case "none" -> "None";
            default -> throw new IllegalArgumentException("Invalid SameSite value: " + value);
        };
    }
}
