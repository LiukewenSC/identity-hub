package com.cu.identityhub.plugin.application.saml;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Base64;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 解析 SAML 应用实例的 application_plugin_attributes。
 *
 * <p>解析失败只返回协议中立的配置错误，不回显 attributes 内容。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SamlApplicationConfigParser {

    /** JSON 处理器。 */
    private final ObjectMapper objectMapper;

    public SamlApplicationConfigParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 解析 SAML 应用配置。
     *
     * @param application 应用实例视图
     * @return 解析后的配置
     * @throws ApplicationPluginException 配置缺失、格式非法或 URL 非法时抛出
     */
    public SamlApplicationConfig parse(ApplicationPluginInstanceView application) {
        try {
            JsonNode root = objectMapper.readTree(application.attributes());
            if (root == null || !root.isObject()) {
                throw invalidConfig();
            }

            String acsUrl = text(root, "acsUrl");
            if (acsUrl == null || !isHttpUrl(acsUrl)) {
                throw invalidConfig();
            }

            String nameIdFormat = text(root, "nameIdFormat");
            if (nameIdFormat == null || nameIdFormat.isBlank()) {
                nameIdFormat = SamlApplicationConfig.FORMAT_UNSPECIFIED;
            }
            if (!SamlApplicationConfig.isSupportedNameIdFormat(nameIdFormat)) {
                throw invalidConfig();
            }

            String nameIdAttribute = text(root, "nameIdAttribute");
            if (nameIdAttribute == null || nameIdAttribute.isBlank()) {
                nameIdAttribute = SamlApplicationConfig.ATTRIBUTE_USERNAME;
            }
            if (!SamlApplicationConfig.isSupportedNameIdAttribute(nameIdAttribute)) {
                throw invalidConfig();
            }

            boolean signResponse = bool(root, "signResponse", false);
            String audience = text(root, "audience");
            // sloUrl 可选：缺失或空白按未登记处理（回送时回落 ACS），写了值必须同 ACS 一样是合法绝对 URL。
            String sloUrl = text(root, "sloUrl");
            if (sloUrl != null && !sloUrl.isBlank() && !isHttpUrl(sloUrl)) {
                throw invalidConfig();
            }
            if (sloUrl != null && sloUrl.isBlank()) {
                sloUrl = null;
            }
            // SP 请求签名证书可选：缺失或空白按未配置处理；写了值必须可解析为 X.509 公钥证书，
            // 否则配置期即拒绝，避免带签名请求进来后才发现没有可信公钥可用。
            X509Certificate spSigningCertificate = parseSpSigningCertificate(root);
            return new SamlApplicationConfig(acsUrl, nameIdFormat, nameIdAttribute, signResponse, audience, sloUrl,
                    spSigningCertificate);
        } catch (JacksonException e) {
            throw invalidConfig();
        }
    }

    /**
     * 解析可选的 SP 请求签名证书：剥离 PEM 头尾与空白后按 Base64 DER 解码为 X.509 证书。
     *
     * @param root 配置 JSON 根节点
     * @return 解析后的证书；未配置或空白时返回空
     */
    private X509Certificate parseSpSigningCertificate(JsonNode root) {
        JsonNode node = root.get("spSigningCertificate");
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isString()) {
            throw invalidConfig();
        }
        String value = node.asString();
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            String normalized = value
                    .replace("-----BEGIN CERTIFICATE-----", "")
                    .replace("-----END CERTIFICATE-----", "")
                    .replaceAll("\\s", "");
            if (normalized.isEmpty()) {
                throw invalidConfig();
            }
            byte[] decoded = Base64.getDecoder().decode(normalized);
            return (X509Certificate) CertificateFactory.getInstance("X.509")
                    .generateCertificate(new ByteArrayInputStream(decoded));
        } catch (ApplicationPluginException e) {
            throw e;
        } catch (Exception e) {
            // 非法证书材料只抛不回显原文的配置错误，证书内容不进异常消息。
            throw invalidConfig();
        }
    }

    /** 判断是否为合法的绝对 HTTP(S) URL。 */
    private boolean isHttpUrl(String value) {
        try {
            URI uri = URI.create(value);
            return uri.isAbsolute()
                    && ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** 读取字符串字段；缺失或类型不符返回 null。 */
    private String text(JsonNode root, String field) {
        JsonNode node = root.get(field);
        return node != null && node.isString() ? node.asString() : null;
    }

    /** 读取布尔字段；缺失时返回默认值，类型不符抛配置错误。 */
    private boolean bool(JsonNode root, String field, boolean defaultValue) {
        JsonNode node = root.get(field);
        if (node == null || node.isNull()) {
            return defaultValue;
        }
        if (!node.isBoolean()) {
            throw invalidConfig();
        }
        return node.asBoolean();
    }

    /** 构造不回显 attributes 内容的配置错误。 */
    private ApplicationPluginException invalidConfig() {
        return new ApplicationPluginException(
                ApplicationPluginErrorCode.INVALID_APPLICATION_CONFIG,
                "invalid_client",
                "Invalid SAML application configuration");
    }
}
