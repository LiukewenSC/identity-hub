package com.example.logindemo.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.util.List;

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

    /** 外部 OIDC 认证源配置。 */
    @Valid
    private Oidc oidc = new Oidc();

    /**
     * 外部 OIDC 认证源配置。
     *
     * @author kewen
     * @since 2026-12-05
     */
    public static class Oidc {

        /** 认证源业务标识。 */
        @NotBlank
        private String enterpriseAuthId = "oidc";

        /** 认证插件标识。 */
        @NotBlank
        private String authId = "system_plugin_oidc";

        /** IdP issuer，必须与 Discovery 和 ID Token 完全一致。 */
        @NotBlank
        private String issuer;

        /** OIDC client_id。 */
        @NotBlank
        private String clientId;

        /** OIDC client_secret，支持环境变量覆盖。 */
        @NotBlank
        private String clientSecret;

        /** IdP 登记的精确回调地址。 */
        @NotBlank
        private String redirectUri;

        /** 前端静态资源根地址，用于回调后跳转。 */
        @NotBlank
        private String frontendBaseUrl = "http://localhost:9001/frontend/login/";

        /** OIDC scope，授权时以空格拼接。 */
        private List<String> scopes = List.of("openid", "profile", "email");

        public String getEnterpriseAuthId() {
            return enterpriseAuthId;
        }

        public void setEnterpriseAuthId(String enterpriseAuthId) {
            this.enterpriseAuthId = enterpriseAuthId;
        }

        public String getAuthId() {
            return authId;
        }

        public void setAuthId(String authId) {
            this.authId = authId;
        }

        public String getIssuer() {
            return issuer;
        }

        public void setIssuer(String issuer) {
            this.issuer = issuer;
        }

        public String getClientId() {
            return clientId;
        }

        public void setClientId(String clientId) {
            this.clientId = clientId;
        }

        public String getClientSecret() {
            return clientSecret;
        }

        public void setClientSecret(String clientSecret) {
            this.clientSecret = clientSecret;
        }

        public String getRedirectUri() {
            return redirectUri;
        }

        public void setRedirectUri(String redirectUri) {
            this.redirectUri = redirectUri;
        }

        public String getFrontendBaseUrl() {
            return frontendBaseUrl;
        }

        public void setFrontendBaseUrl(String frontendBaseUrl) {
            this.frontendBaseUrl = frontendBaseUrl;
        }

        public List<String> getScopes() {
            return scopes;
        }

        public void setScopes(List<String> scopes) {
            this.scopes = scopes;
        }
    }

    public Oidc getOidc() {
        return oidc;
    }

    public void setOidc(Oidc oidc) {
        this.oidc = oidc;
    }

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
