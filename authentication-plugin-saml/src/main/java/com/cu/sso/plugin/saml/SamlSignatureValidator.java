package com.cu.sso.plugin.saml;

import com.cu.sso.plugin.core.model.AuthenticationPluginException;
import com.cu.sso.plugin.core.model.PluginErrorCode;
import org.opensaml.saml.saml2.core.Assertion;
import org.opensaml.saml.saml2.core.Response;
import org.opensaml.saml.security.impl.SAMLSignatureProfileValidator;
import org.opensaml.security.x509.BasicX509Credential;
import org.opensaml.xmlsec.signature.Signature;
import org.opensaml.xmlsec.signature.support.SignatureValidator;

/**
 * SAML 签名校验器：只信任实例配置的 IdP 证书，不信任断言内 KeyInfo。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SamlSignatureValidator {

    /**
     * 校验 Response 与 Assertion 上的签名。
     * Response 已签名时其子断言受 Response 签名保护；否则断言自身必须签名。
     */
    public void validate(Response response, SamlPluginConfig config) {
        BasicX509Credential credential = new BasicX509Credential(config.getIdpCertificate());
        boolean responseSigned = response.getSignature() != null;
        if (responseSigned) {
            validateSignature(response.getSignature(), credential);
        }

        var assertions = response.getAssertions();
        boolean anyAssertionSigned = false;
        for (Assertion assertion : assertions) {
            if (assertion.getSignature() != null) {
                validateSignature(assertion.getSignature(), credential);
                anyAssertionSigned = true;
            }
        }

        if (!responseSigned) {
            if (assertions.isEmpty() || !anyAssertionSigned) {
                throw signatureRequired();
            }
            for (Assertion assertion : assertions) {
                if (assertion.getSignature() == null) {
                    throw signatureRequired();
                }
            }
        }
    }

    private void validateSignature(Signature signature, BasicX509Credential credential) {
        try {
            new SAMLSignatureProfileValidator().validate(signature);
            SignatureValidator.validate(signature, credential);
        } catch (Exception e) {
            throw new AuthenticationPluginException(
                    PluginErrorCode.AUTHENTICATION_FAILED, "SAML_SIGNATURE_INVALID");
        }
    }

    private AuthenticationPluginException signatureRequired() {
        return new AuthenticationPluginException(
                PluginErrorCode.AUTHENTICATION_FAILED, "SAML_SIGNATURE_REQUIRED");
    }
}
