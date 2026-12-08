package com.cu.sso.application.saml;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * SAML IdP metadata 端点：发布 entityID、签名证书、HTTP-Redirect SSO 地址与 NameID 格式。
 *
 * <p>本版本不发布 SingleLogoutService，避免 SP 在本地登出时调用不存在的 SLO 端点。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
@RestController
public class SamlMetadataController {

    /** IdP 签名密钥服务。 */
    private final SamlIdpKeyService keyService;

    public SamlMetadataController(SamlIdpKeyService keyService) {
        this.keyService = keyService;
    }

    /**
     * 返回当前 identity-hub 的 SAML IdP metadata。
     *
     * @return XML 响应
     * @throws IllegalStateException 无法从当前请求解析 metadata base URL 时抛出
     */
    @GetMapping({SamlRequestContext.METADATA_PATH, "/saml/metadata"})
    public ResponseEntity<String> metadata() {
        String entityId = SamlRequestContext.currentMetadataUrl();
        String ssoUrl = SamlRequestContext.currentSsoUrl();
        if (entityId == null || ssoUrl == null) {
            throw new IllegalStateException("Unable to resolve SAML metadata base URL");
        }
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_XML)
                .body(buildMetadata(entityId, ssoUrl, keyService.certificateBase64()));
    }

    /** 构造 metadata XML；entityID 与 SSO 地址来自当前请求。 */
    String buildMetadata(String entityId, String ssoUrl, String certificateBase64) {
        String escapedEntityId = SamlXmlSupport.escapeXml(entityId);
        String escapedSsoUrl = SamlXmlSupport.escapeXml(ssoUrl);
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <md:EntityDescriptor xmlns:md="urn:oasis:names:tc:SAML:2.0:metadata"
                                     xmlns:ds="http://www.w3.org/2000/09/xmldsig#"
                                     entityID="%s">
                  <md:IDPSSODescriptor WantAuthnRequestsSigned="false"
                                       protocolSupportEnumeration="urn:oasis:names:tc:SAML:2.0:protocol">
                    <md:KeyDescriptor use="signing">
                      <ds:KeyInfo>
                        <ds:X509Data>
                          <ds:X509Certificate>%s</ds:X509Certificate>
                        </ds:X509Data>
                      </ds:KeyInfo>
                    </md:KeyDescriptor>
                    <md:NameIDFormat>%s</md:NameIDFormat>
                    <md:NameIDFormat>%s</md:NameIDFormat>
                    <md:NameIDFormat>%s</md:NameIDFormat>
                    <md:NameIDFormat>%s</md:NameIDFormat>
                    <md:SingleSignOnService Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-Redirect"
                                            Location="%s"/>
                  </md:IDPSSODescriptor>
                </md:EntityDescriptor>
                """.formatted(
                escapedEntityId,
                certificateBase64,
                SamlApplicationConfig.FORMAT_UNSPECIFIED,
                SamlApplicationConfig.FORMAT_EMAIL_ADDRESS,
                SamlApplicationConfig.FORMAT_PERSISTENT,
                SamlApplicationConfig.FORMAT_TRANSIENT,
                escapedSsoUrl);
    }
}
