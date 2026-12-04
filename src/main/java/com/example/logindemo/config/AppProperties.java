package com.example.logindemo.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 登录 Demo 配置属性：绑定 application.yml 中 login-demo.* 前缀的属性。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Component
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
}
