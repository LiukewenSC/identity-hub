package com.cu.identityhub.kernel.internalclient;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 内部应用登录配置：管理端与用户端作为机密客户端时回环调用本机 OIDC 端点的 issuer 基址。
 *
 * @author kewen
 * @since 2026-12-11
 */
@Component
@ConfigurationProperties(prefix = "identity-hub.internal-app")
public class InternalAppProperties {

    /** OIDC issuer 基址（无尾斜杠），token/JWKS/discovery 均相对此地址发现。 */
    private String issuerBaseUrl = "http://localhost:9001";

    /**
     * 返回 issuer 基址。
     *
     * @return issuer 基址
     */
    public String getIssuerBaseUrl() {
        return issuerBaseUrl;
    }

    /**
     * 设置 issuer 基址。
     *
     * @param issuerBaseUrl issuer 基址
     */
    public void setIssuerBaseUrl(String issuerBaseUrl) {
        this.issuerBaseUrl = issuerBaseUrl;
    }

    /**
     * 返回去掉尾斜杠后的 issuer 基址，供 issuer 比对与端点拼接共用同一形态。
     *
     * @return 规范化后的 issuer 基址
     */
    public String normalizedIssuerBaseUrl() {
        if (issuerBaseUrl == null || issuerBaseUrl.isBlank()) {
            return "http://localhost:9001";
        }
        String value = issuerBaseUrl.trim();
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }
}
