package com.cu.sso.plugin.saml;

import com.cu.sso.plugin.core.model.AuthenticationPluginException;
import com.cu.sso.plugin.core.model.PluginErrorCode;
import org.opensaml.core.xml.XMLObject;
import org.opensaml.core.xml.config.XMLObjectProviderRegistrySupport;
import org.opensaml.core.xml.io.Marshaller;
import org.opensaml.core.xml.io.MarshallerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.Deflater;

/**
 * SAML XML 编解码工具：安全解析、OpenSAML 序列化与 Redirect binding 编码。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class SamlXmlSupport {

    private SamlXmlSupport() {
    }

    /**
     * 以禁用 DOCTYPE、外部实体与外部 DTD 的方式解析 XML。
     * SAMLResponse 来自外部 IdP，解析器不能扩展任何外部资源。
     */
    public static Document parseSafely(String xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            return factory.newDocumentBuilder().parse(
                    new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw invalidResponse();
        }
    }

    /**
     * 把 OpenSAML 对象序列化为带 XML 声明的字符串。
     *
     * @throws IllegalStateException 序列化失败时抛出
     */
    public static String marshallToString(XMLObject xmlObject) {
        try {
            MarshallerFactory marshallerFactory = XMLObjectProviderRegistrySupport.getMarshallerFactory();
            Marshaller marshaller = marshallerFactory.getMarshaller(xmlObject);
            Element element = marshaller.marshall(xmlObject);
            Transformer transformer = TransformerFactory.newInstance().newTransformer();
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
            java.io.StringWriter writer = new java.io.StringWriter();
            transformer.transform(new DOMSource(element), new StreamResult(writer));
            return writer.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Unable to serialize SAML XML", e);
        }
    }

    /** 按 SAML HTTP-Redirect binding 要求做 Deflate 压缩后 Base64 编码。 */
    public static String deflateAndBase64Encode(String input) {
        byte[] bytes = input.getBytes(StandardCharsets.UTF_8);
        Deflater deflater = new Deflater(Deflater.DEFLATED, true);
        try {
            deflater.setInput(bytes);
            deflater.finish();
            ByteArrayOutputStream output = new ByteArrayOutputStream(bytes.length);
            byte[] buffer = new byte[1024];
            while (!deflater.finished()) {
                int count = deflater.deflate(buffer);
                output.write(buffer, 0, count);
            }
            return Base64.getEncoder().encodeToString(output.toByteArray());
        } finally {
            deflater.end();
        }
    }

    /** 严格 Base64 解码 SAMLResponse；空白字符允许存在但非法字符会被拒绝。 */
    public static String base64Decode(String input) {
        try {
            String compact = input.replaceAll("\\s", "");
            return new String(Base64.getDecoder().decode(compact), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw invalidResponse();
        }
    }

    private static AuthenticationPluginException invalidResponse() {
        return new AuthenticationPluginException(PluginErrorCode.AUTHENTICATION_FAILED, "SAML_INVALID_RESPONSE");
    }
}
