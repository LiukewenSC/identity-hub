package com.cu.identityhub.plugin.application.saml;

import java.util.List;
import java.util.stream.Collectors;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * SAML IdP metadata 端点：发布 entityID、签名证书、HTTP-Redirect SSO 地址、NameID 格式与
 * SingleLogoutService（Redirect/POST 双绑定，指向宿主统一登出入口的 SAML 实例）。
 *
 * @author kewen
 * @since 2026-12-07
 */
@RestController
public class SamlMetadataController {

    /** IdP 签名密钥服务。 */
    private final SamlSigningKeyManager keyManager;

    public SamlMetadataController(SamlSigningKeyManager keyManager) {
        this.keyManager = keyManager;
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
        String sloUrl = SamlRequestContext.currentSloUrl();
        if (entityId == null || ssoUrl == null || sloUrl == null) {
            throw new IllegalStateException("Unable to resolve SAML metadata base URL");
        }
        // 每次请求读取最新 key set：发布 ACTIVE/NEXT/RETIRED，ACTIVE 第一，避免轮转后仍返回旧证书。
        List<String> certificates = keyManager.publishedIdpKeys().stream()
                .map(SamlSigningKeyManager.SamlIdpKey::certificateBase64)
                .toList();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_XML)
                .header("Cache-Control", "no-cache")
                .body(buildMetadata(entityId, ssoUrl, sloUrl, certificates));
    }

    /** 构造 metadata XML；entityID 与 SSO/SLO 地址来自当前请求，证书按 ACTIVE/NEXT/RETIRED 顺序输出。 */
    String buildMetadata(String entityId, String ssoUrl, String sloUrl, List<String> certificates) {
        String escapedEntityId = SamlXmlSupport.escapeXml(entityId);
        String escapedSsoUrl = SamlXmlSupport.escapeXml(ssoUrl);
        String escapedSloUrl = SamlXmlSupport.escapeXml(sloUrl);
        // SAML metadata 允许多个 KeyDescriptor；按传入顺序输出，ACTIVE 证书排第一。
        String keyDescriptors = certificates.stream()
                .map(this::keyDescriptor)
                .collect(Collectors.joining());
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <md:EntityDescriptor xmlns:md="urn:oasis:names:tc:SAML:2.0:metadata"
                                     xmlns:ds="http://www.w3.org/2000/09/xmldsig#"
                                     entityID="%s">
                  <md:IDPSSODescriptor WantAuthnRequestsSigned="false"
                                       protocolSupportEnumeration="urn:oasis:names:tc:SAML:2.0:protocol">
                %s    <md:SingleLogoutService Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-Redirect"
                                             Location="%s"/>
                      <md:SingleLogoutService Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST"
                                             Location="%s"/>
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
                keyDescriptors,
                escapedSloUrl,
                escapedSloUrl,
                SamlApplicationConfig.FORMAT_UNSPECIFIED,
                SamlApplicationConfig.FORMAT_EMAIL_ADDRESS,
                SamlApplicationConfig.FORMAT_PERSISTENT,
                SamlApplicationConfig.FORMAT_TRANSIENT,
                escapedSsoUrl);
    }

    private String keyDescriptor(String certificateBase64) {
        // 每张证书单独一个 KeyDescriptor：只取第一张的 SP 会拿到 ACTIVE，支持多证书的 SP 可同时验旧断言。
        return """
                    <md:KeyDescriptor use="signing">
                      <ds:KeyInfo>
                        <ds:X509Data>
                          <ds:X509Certificate>%s</ds:X509Certificate>
                        </ds:X509Data>
                      </ds:KeyInfo>
                    </md:KeyDescriptor>
                """.formatted(certificateBase64);
    }
}
