package com.cu.identityhub.plugin.application.saml;

import java.security.cert.X509Certificate;

/**
 * SAML 应用实例的插件私有配置。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class SamlApplicationConfig {

    /** NameID 未指定格式。 */
    public static final String FORMAT_UNSPECIFIED = "urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified";

    /** NameID 邮箱格式。 */
    public static final String FORMAT_EMAIL_ADDRESS = "urn:oasis:names:tc:SAML:1.1:nameid-format:emailAddress";

    /** NameID 持久标识格式。 */
    public static final String FORMAT_PERSISTENT = "urn:oasis:names:tc:SAML:2.0:nameid-format:persistent";

    /** NameID 临时标识格式。 */
    public static final String FORMAT_TRANSIENT = "urn:oasis:names:tc:SAML:2.0:nameid-format:transient";

    /** 用户名属性来源。 */
    public static final String ATTRIBUTE_USERNAME = "username";

    /** 邮箱属性来源。 */
    public static final String ATTRIBUTE_EMAIL = "email";

    /** 用户工号属性来源。 */
    public static final String ATTRIBUTE_EMPLOYEE_NO = "employeeNo";

    /** 显示名属性来源。 */
    public static final String ATTRIBUTE_DISPLAY_NAME = "displayName";

    /** SP 的断言消费服务地址。 */
    private final String acsUrl;

    /** 默认 NameID 格式。 */
    private final String nameIdFormat;

    /** 未指定格式时使用的用户属性来源。 */
    private final String nameIdAttribute;

    /** 是否同时签名 Response。 */
    private final boolean signResponse;

    /** AudienceRestriction 覆盖值；为空时使用应用实例 key。 */
    private final String audience;

    /** SP 的单点退出服务地址（LogoutResponse 回送目标）；为空时回落 ACS 地址。 */
    private final String sloUrl;

    /** SP 请求签名证书（公钥）；未配置时为空，带签名请求按无可信公钥拒绝。 */
    private final X509Certificate spSigningCertificate;

    public SamlApplicationConfig(String acsUrl,
                                 String nameIdFormat,
                                 String nameIdAttribute,
                                 boolean signResponse,
                                 String audience,
                                 String sloUrl,
                                 X509Certificate spSigningCertificate) {
        this.acsUrl = acsUrl;
        this.nameIdFormat = nameIdFormat;
        this.nameIdAttribute = nameIdAttribute;
        this.signResponse = signResponse;
        this.audience = audience;
        this.sloUrl = sloUrl;
        this.spSigningCertificate = spSigningCertificate;
    }

    /** 返回 SP 的 ACS 地址。 */
    public String getAcsUrl() {
        return acsUrl;
    }

    /** 返回 SP 的 SLO 地址；未配置时返回空（回送时回落 ACS，见 {@link #effectiveSloUrl()}）。 */
    public String getSloUrl() {
        return sloUrl;
    }

    /** 返回实际回送 LogoutResponse 的地址：登记了 sloUrl 用之，未登记回落 ACS 以兼容存量实例。 */
    public String effectiveSloUrl() {
        return sloUrl == null || sloUrl.isBlank() ? acsUrl : sloUrl;
    }

    /** 返回默认 NameID 格式。 */
    public String getNameIdFormat() {
        return nameIdFormat;
    }

    /** 返回未指定格式时使用的用户属性来源。 */
    public String getNameIdAttribute() {
        return nameIdAttribute;
    }

    /** 返回是否同时签名 Response。 */
    public boolean isSignResponse() {
        return signResponse;
    }

    /** 返回 AudienceRestriction 覆盖值；可能为空。 */
    public String getAudience() {
        return audience;
    }

    /** 返回 SP 请求签名证书；未配置时返回空。 */
    public X509Certificate getSpSigningCertificate() {
        return spSigningCertificate;
    }

    /**
     * 返回有效的 Audience 值：配置了覆盖值则使用覆盖值，否则使用应用实例 key。
     *
     * @param applicationKey 应用实例 key（SP entityID）
     * @return 断言中使用的 Audience
     */
    public String effectiveAudience(String applicationKey) {
        return audience == null || audience.isBlank() ? applicationKey : audience;
    }

    /**
     * 判断 NameID 格式是否受支持。
     *
     * @param value 格式 URI
     * @return 受支持返回 true
     */
    public static boolean isSupportedNameIdFormat(String value) {
        return FORMAT_UNSPECIFIED.equals(value)
                || FORMAT_EMAIL_ADDRESS.equals(value)
                || FORMAT_PERSISTENT.equals(value)
                || FORMAT_TRANSIENT.equals(value);
    }

    /**
     * 判断 NameID 属性来源是否受支持。
     *
     * @param value 属性来源键
     * @return 受支持返回 true
     */
    public static boolean isSupportedNameIdAttribute(String value) {
        return ATTRIBUTE_USERNAME.equals(value)
                || ATTRIBUTE_EMAIL.equals(value)
                || ATTRIBUTE_EMPLOYEE_NO.equals(value)
                || ATTRIBUTE_DISPLAY_NAME.equals(value);
    }
}
