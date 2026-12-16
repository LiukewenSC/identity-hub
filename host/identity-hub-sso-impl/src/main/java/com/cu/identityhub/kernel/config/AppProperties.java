package com.cu.identityhub.kernel.config;

import com.cu.identityhub.kernel.web.security.SessionCookieSettings;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * 登录 Demo 配置属性：绑定 application.yml 中 login-demo.* 前缀的属性。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Component
@Validated
@ConfigurationProperties(prefix = "login-demo")
public class AppProperties {

    /** sp_code 的 AES-256 密钥，必须为 32 字节；SpCodeCipher 启动时校验。 */
    private String spCodeSecret;

    /** 登录态有效期（秒），默认 1800。 */
    private int loginStateTtlSeconds = 1800;

    /** 认证轨迹有效期（秒），默认 3600。 */
    private int traceTtlSeconds = 3600;

    /** 登录会话有效期（秒），默认 7200。 */
    private int sessionTtlSeconds = 7200;

    /** OAuth 授权码有效期（秒），默认 300。 */
    private int oauthCodeTtlSeconds = 300;

    /** Access Token 有效期（秒），默认 3600。 */
    private int accessTokenTtlSeconds = 3600;

    /** 前端静态资源根地址，用于协议回调后跳转。 */
    private String frontendBaseUrl = "http://localhost:9001/frontend/login/";

    /**
     * 会话类 Cookie 是否设置 Secure（仅经 HTTPS 携带），默认关以便本地 HTTP 开发；
     * prod profile 下未开启时由 {@link CookieSecurityStartupGuard} 拒绝启动。
     */
    private boolean cookieSecure;

    /** 会话类 Cookie 的 SameSite 值，默认 Lax（三处写入方共用同一配置出口）。 */
    private String cookieSameSite = "Lax";

    public String getSpCodeSecret() {
        return spCodeSecret;
    }

    public void setSpCodeSecret(String spCodeSecret) {
        this.spCodeSecret = spCodeSecret;
    }

    public int getLoginStateTtlSeconds() {
        return loginStateTtlSeconds;
    }

    public void setLoginStateTtlSeconds(int loginStateTtlSeconds) {
        this.loginStateTtlSeconds = loginStateTtlSeconds;
    }

    public int getTraceTtlSeconds() {
        return traceTtlSeconds;
    }

    public void setTraceTtlSeconds(int traceTtlSeconds) {
        this.traceTtlSeconds = traceTtlSeconds;
    }

    public int getSessionTtlSeconds() {
        return sessionTtlSeconds;
    }

    public void setSessionTtlSeconds(int sessionTtlSeconds) {
        this.sessionTtlSeconds = sessionTtlSeconds;
    }

    public int getOauthCodeTtlSeconds() {
        return oauthCodeTtlSeconds;
    }

    public void setOauthCodeTtlSeconds(int oauthCodeTtlSeconds) {
        this.oauthCodeTtlSeconds = oauthCodeTtlSeconds;
    }

    public int getAccessTokenTtlSeconds() {
        return accessTokenTtlSeconds;
    }

    public void setAccessTokenTtlSeconds(int accessTokenTtlSeconds) {
        this.accessTokenTtlSeconds = accessTokenTtlSeconds;
    }

    public String getFrontendBaseUrl() {
        return frontendBaseUrl;
    }

    public void setFrontendBaseUrl(String frontendBaseUrl) {
        this.frontendBaseUrl = frontendBaseUrl;
    }

    public boolean isCookieSecure() {
        return cookieSecure;
    }

    public void setCookieSecure(boolean cookieSecure) {
        this.cookieSecure = cookieSecure;
    }

    public String getCookieSameSite() {
        return cookieSameSite;
    }

    public void setCookieSameSite(String cookieSameSite) {
        this.cookieSameSite = cookieSameSite;
    }

    /**
     * 把扁平配置转换为会话 Cookie 的统一安全设置（规范化 SameSite 并拒绝非法值）。
     *
     * @return Cookie 安全设置
     */
    public SessionCookieSettings sessionCookieSettings() {
        return new SessionCookieSettings(cookieSecure, cookieSameSite);
    }

}
