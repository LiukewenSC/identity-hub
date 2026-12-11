package com.cu.identityhub.plugin.authentication.saml;

import com.cu.identityhub.core.exception.ErrorDefinition;

/**
 * SAML 认证插件的稳定错误定义。
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class SamlPluginErrors {

    /** SAML 响应格式非法。 */
    public static final ErrorDefinition SAML_INVALID_RESPONSE =
            new ErrorDefinition("SAML_INVALID_RESPONSE", "Invalid SAML response");
    /** NameID 缺失或为空白。 */
    public static final ErrorDefinition SAML_INVALID_NAME_ID =
            new ErrorDefinition("SAML_INVALID_NAME_ID", "Invalid SAML NameID");
    /** 响应签名无效。 */
    public static final ErrorDefinition SAML_SIGNATURE_INVALID =
            new ErrorDefinition("SAML_SIGNATURE_INVALID", "SAML signature is invalid");
    /** 响应缺少必需签名。 */
    public static final ErrorDefinition SAML_SIGNATURE_REQUIRED =
            new ErrorDefinition("SAML_SIGNATURE_REQUIRED", "SAML signature is required");

    private SamlPluginErrors() {
    }
}
