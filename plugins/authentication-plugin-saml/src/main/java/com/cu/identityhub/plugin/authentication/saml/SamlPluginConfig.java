package com.cu.identityhub.plugin.authentication.saml;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Base64;

/**
 * SAML 插件从认证源实例 auth_plugin_attributes 中解析出的配置。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class SamlPluginConfig {

    public static final String DEFAULT_NAME_ID_FORMAT =
            "urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified";
    public static final String DEFAULT_DISPLAY_NAME_ATTRIBUTE = "displayName";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final String idpEntityId;
    private final String idpSsoUrl;
    private final String spEntityId;
    private final String acsUrl;
    private final X509Certificate idpCertificate;
    private final String nameIdFormat;
    private final String displayNameAttribute;

    private SamlPluginConfig(String idpEntityId, String idpSsoUrl, String spEntityId, String acsUrl,
                             X509Certificate idpCertificate, String nameIdFormat,
                             String displayNameAttribute) {
        this.idpEntityId = idpEntityId;
        this.idpSsoUrl = idpSsoUrl;
        this.spEntityId = spEntityId;
        this.acsUrl = acsUrl;
        this.idpCertificate = idpCertificate;
        this.nameIdFormat = nameIdFormat;
        this.displayNameAttribute = displayNameAttribute;
    }

    /**
     * 解析并校验认证源实例配置。
     *
     * @param json 实例 attributes 中的 JSON 配置
     * @return 校验后的不可变配置
     * @throws AuthenticationException 必填字段缺失、证书非法或格式错误时抛出
     */
    public static SamlPluginConfig fromJson(String json) {
        try {
            if (json == null || json.isBlank()) {
                throw invalidConfig();
            }
            JsonNode node = OBJECT_MAPPER.readTree(json);
            if (node == null || !node.isObject()) {
                throw invalidConfig();
            }
            String idpEntityId = requiredText(node, "idpEntityId");
            String idpSsoUrl = requiredText(node, "idpSsoUrl");
            String spEntityId = requiredText(node, "spEntityId");
            String acsUrl = requiredText(node, "acsUrl");
            X509Certificate idpCertificate = parseCertificate(requiredText(node, "idpCertificate"));
            String nameIdFormat = optionalText(node, "nameIdFormat", DEFAULT_NAME_ID_FORMAT);
            String displayNameAttribute = optionalText(node, "displayNameAttribute",
                    DEFAULT_DISPLAY_NAME_ATTRIBUTE);
            return new SamlPluginConfig(idpEntityId, idpSsoUrl, spEntityId, acsUrl,
                    idpCertificate, nameIdFormat, displayNameAttribute);
        } catch (AuthenticationException e) {
            throw e;
        } catch (Exception e) {
            throw invalidConfig();
        }
    }

    private static String requiredText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isString() || value.asString().isBlank()) {
            throw invalidConfig();
        }
        return value.asString();
    }

    private static String optionalText(JsonNode node, String field, String defaultValue) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return defaultValue;
        }
        if (!value.isString()) {
            throw invalidConfig();
        }
        return value.asString().isBlank() ? defaultValue : value.asString();
    }

    private static X509Certificate parseCertificate(String value) throws Exception {
        String normalized = value
                .replace("-----BEGIN CERTIFICATE-----", "")
                .replace("-----END CERTIFICATE-----", "")
                .replaceAll("\\s", "");
        byte[] decoded = Base64.getDecoder().decode(normalized);
        CertificateFactory factory = CertificateFactory.getInstance("X.509");
        return (X509Certificate) factory.generateCertificate(new ByteArrayInputStream(decoded));
    }

    private static AuthenticationException invalidConfig() {
        return AuthenticationException.config(
                AuthenticationPluginErrors.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG);
    }

    public String getIdpEntityId() {
        return idpEntityId;
    }

    public String getIdpSsoUrl() {
        return idpSsoUrl;
    }

    public String getSpEntityId() {
        return spEntityId;
    }

    public String getAcsUrl() {
        return acsUrl;
    }

    public X509Certificate getIdpCertificate() {
        return idpCertificate;
    }

    public String getNameIdFormat() {
        return nameIdFormat;
    }

    public String getDisplayNameAttribute() {
        return displayNameAttribute;
    }
}
