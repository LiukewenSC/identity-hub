package com.cu.identityhub.plugin.application.saml;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.Deflater;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.opensaml.core.xml.XMLObject;
import org.opensaml.core.xml.config.XMLObjectProviderRegistrySupport;
import org.opensaml.core.xml.io.Marshaller;
import org.opensaml.core.xml.io.MarshallerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * SAML XML 编解码工具：安全解析、OpenSAML 序列化与 Redirect binding 编解码。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class SamlXmlSupport {

    /** Redirect 解压后 XML 的字节上限；SAMLRequest 是 SP 构造的小型协议消息，超限按非法请求拒绝，防 zip 炸弹。 */
    private static final int MAX_INFLATED_BYTES = 256 * 1024;

    private SamlXmlSupport() {
    }

    /**
     * 以禁用 DOCTYPE、外部实体与外部 DTD 的方式解析 XML。
     *
     * <p>SAMLRequest 来自外部 SP，解析器不能扩展任何外部资源。</p>
     *
     * @param xml XML 文本
     * @return 安全解析后的 DOM 文档
     * @throws IllegalArgumentException XML 非法或包含危险外部资源声明时抛出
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
            throw new IllegalArgumentException("Invalid SAML XML", e);
        }
    }

    /**
     * 把 OpenSAML 对象序列化为带 XML 声明的字符串。
     *
     * @param xmlObject OpenSAML 对象
     * @return XML 文本
     * @throws IllegalStateException 序列化失败时抛出
     */
    public static String marshallToString(XMLObject xmlObject) {
        try {
            MarshallerFactory marshallerFactory = XMLObjectProviderRegistrySupport.getMarshallerFactory();
            Marshaller marshaller = marshallerFactory.getMarshaller(xmlObject);
            Element element = marshaller.marshall(xmlObject);
            Transformer transformer = TransformerFactory.newInstance().newTransformer();
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
            StringWriter writer = new StringWriter();
            transformer.transform(new DOMSource(element), new StreamResult(writer));
            return writer.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Unable to serialize SAML XML", e);
        }
    }

    /**
     * 按 SAML HTTP-Redirect binding 要求做 Deflate 压缩后 Base64 编码。
     *
     * @param input 原始 XML
     * @return 压缩并 Base64 编码后的文本
     */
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

    /**
     * 解码 SAML HTTP-Redirect binding 的 SAMLRequest。
     *
     * <p>部分容器会把未编码的 {@code +} 解析成空格，这里先还原再 Base64 解码。解压过程设字节上限，
     * 超出上限即停止并按非法编码处理，避免高压缩比载荷在解压阶段耗尽内存（zip 炸弹）；
     * AuthnRequest 与 LogoutRequest 两条 Redirect 路径共用本方法，上限对两条路径同时生效。</p>
     *
     * @param input Base64 编码的 Deflate 数据
     * @return 解压后的 XML 文本
     * @throws IllegalArgumentException Base64 或 Deflate 数据非法、解压结果超出上限时抛出
     */
    public static String inflateAndBase64Decode(String input) {
        if (input == null || input.isBlank()) {
            throw new IllegalArgumentException("SAMLRequest is blank");
        }
        try {
            byte[] compressed = Base64.getDecoder().decode(input.replace(' ', '+'));
            try (InflaterInputStream stream = new InflaterInputStream(
                    new ByteArrayInputStream(compressed), new Inflater(true))) {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int total = 0;
                int read;
                while ((read = stream.read(buffer)) != -1) {
                    total += read;
                    if (total > MAX_INFLATED_BYTES) {
                        throw new IllegalArgumentException("SAMLRequest exceeds size limit");
                    }
                    output.write(buffer, 0, read);
                }
                return new String(output.toByteArray(), StandardCharsets.UTF_8);
            }
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid SAMLRequest encoding", e);
        }
    }

    /**
     * 解码普通 Base64 文本。
     *
     * @param input Base64 文本
     * @return 解码后的 UTF-8 文本
     * @throws IllegalArgumentException Base64 非法时抛出
     */
    public static String base64Decode(String input) {
        try {
            return new String(Base64.getDecoder().decode(input.replace(' ', '+')), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid Base64", e);
        }
    }

    /**
     * 把 XML 文本中的特殊字符转义为实体。
     *
     * @param value 原始文本
     * @return 可安全放入 XML 属性或文本节点的文本
     */
    public static String escapeXml(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
