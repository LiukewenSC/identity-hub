package com.cu.identityhub.kernel.config;

import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * 会话 Cookie 安全启动守卫：镜像缓存装配的生产守卫写法，在 prod profile 下要求
 * 会话 Cookie 已启用 Secure，未达标直接拒绝启动，而不是带着明文可携带的会话
 * Cookie 上线。同理 SameSite=None 必须配 Secure，否则浏览器会丢弃 Cookie 导致
 * 登录态静默失效，同样在任意 profile 下拒绝启动。
 *
 * @author kewen
 * @since 2026-12-16
 */
@Component
public class CookieSecurityStartupGuard {

    /**
     * 校验 Cookie 安全配置；prod 未启用 Secure 或 None 未配 Secure 时抛出。
     *
     * @param appProperties 应用配置（Cookie 安全属性）
     * @param environment   运行环境（判定 prod profile）
     * @throws IllegalStateException 配置不满足生产安全要求时抛出
     */
    public CookieSecurityStartupGuard(AppProperties appProperties, Environment environment) {
        boolean secure = appProperties.isCookieSecure();
        var settings = appProperties.sessionCookieSettings();
        if ("None".equals(settings.sameSite()) && !secure) {
            throw new IllegalStateException(
                    "Session cookie SameSite=None requires login-demo.cookie-secure=true");
        }
        if (environment.acceptsProfiles(Profiles.of("prod")) && !secure) {
            throw new IllegalStateException(
                    "Production profile requires login-demo.cookie-secure=true for session cookies");
        }
    }
}
