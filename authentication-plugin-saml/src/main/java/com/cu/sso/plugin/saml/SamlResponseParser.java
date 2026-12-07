package com.cu.sso.plugin.saml;

import com.cu.sso.plugin.core.model.AuthenticationPluginException;
import com.cu.sso.plugin.core.model.PluginErrorCode;
import org.opensaml.core.xml.config.XMLObjectProviderRegistrySupport;
import org.opensaml.core.xml.io.Unmarshaller;
import org.opensaml.core.xml.io.UnmarshallerFactory;
import org.opensaml.saml.saml2.core.Response;
import org.w3c.dom.Element;

/**
 * SAMLResponse 解析器：Base64 解码、安全 XML 解析并反序列化为 OpenSAML Response。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SamlResponseParser {

    /**
     * 把外部 IdP 回传的 SAMLResponse 解析为 OpenSAML 对象。
     *
     * @param samlResponse POST 表单中的 Base64 编码响应
     * @return 反序列化后的 SAML Response
     * @throws AuthenticationPluginException 响应为空、XML 非法或结构不是 SAMLResponse 时抛出
     */
    public Response parse(String samlResponse) {
        if (samlResponse == null || samlResponse.isBlank()) {
            throw invalidResponse();
        }
        SamlOpenSamlBootstrap.initialize();
        try {
            String xml = SamlXmlSupport.base64Decode(samlResponse);
            Element element = SamlXmlSupport.parseSafely(xml).getDocumentElement();
            UnmarshallerFactory unmarshallerFactory =
                    XMLObjectProviderRegistrySupport.getUnmarshallerFactory();
            Unmarshaller unmarshaller = unmarshallerFactory.getUnmarshaller(element);
            if (unmarshaller == null) {
                throw invalidResponse();
            }
            Object unmarshalled = unmarshaller.unmarshall(element);
            if (!(unmarshalled instanceof Response response)) {
                throw invalidResponse();
            }
            return response;
        } catch (AuthenticationPluginException e) {
            throw e;
        } catch (Exception e) {
            throw invalidResponse();
        }
    }

    private AuthenticationPluginException invalidResponse() {
        return new AuthenticationPluginException(PluginErrorCode.AUTHENTICATION_FAILED, "SAML_INVALID_RESPONSE");
    }
}
