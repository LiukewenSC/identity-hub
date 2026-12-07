package com.cu.sso.server.config;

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

    /** 本地演示 OIDC 客户端密钥，优先于本地密钥文件。 */
    private String oidcClientSecret = "";

    /** 本地演示 OIDC 客户端密钥文件。 */
    private String oidcClientSecretFile = "data/oidc-client-secret.txt";

    /** 本地演示邮箱验证码 SMTP 配置 JSON 文件。 */
    private String emailCodeConfigFile = "data/email-code-config.json";

    /** 管理接口静态令牌；为空时管理接口整体禁用。 */
    private String adminToken = "";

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

    public String getOidcClientSecret() {
        return oidcClientSecret;
    }

    public void setOidcClientSecret(String oidcClientSecret) {
        this.oidcClientSecret = oidcClientSecret;
    }

    public String getOidcClientSecretFile() {
        return oidcClientSecretFile;
    }

    public void setOidcClientSecretFile(String oidcClientSecretFile) {
        this.oidcClientSecretFile = oidcClientSecretFile;
    }

    public String getEmailCodeConfigFile() {
        return emailCodeConfigFile;
    }

    public void setEmailCodeConfigFile(String emailCodeConfigFile) {
        this.emailCodeConfigFile = emailCodeConfigFile;
    }

    public String getAdminToken() {
        return adminToken;
    }

    public void setAdminToken(String adminToken) {
        this.adminToken = adminToken;
    }
}
