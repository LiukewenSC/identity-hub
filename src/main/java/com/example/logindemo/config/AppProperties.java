package com.example.logindemo.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "login-demo")
public class AppProperties {

    private String spCodeSecret;
    private int loginStateTtlSeconds = 1800;
    private int traceTtlSeconds = 3600;
    private int sessionTtlSeconds = 7200;
    private int oauthCodeTtlSeconds = 300;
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
