package com.cu.identityhub.plugin.application.saml;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.Map;
import org.opensaml.security.x509.BasicX509Credential;
import org.opensaml.xmlsec.signature.Signature;
import org.opensaml.xmlsec.signature.support.SignatureValidator;

/**
 * SP 请求签名校验与信任分级：Redirect 绑定按表单编码重建签名原文验签，POST 绑定用 OpenSAML
 * 验 XML 签名；无证书带签名、验签失败分别由调用方映射为各自契约错误，本类不抛宿主异常。
 *
 * @author kewen
 * @since 2026-12-16
 */
final class SamlRequestSignatureVerifier {

    /** SigAlg URI（RSA-SHA256）。 */
    private static final String ALG_RSA_SHA256 = "http://www.w3.org/2001/04/xmldsig-more#rsa-sha256";

    /** SigAlg URI（RSA-SHA384）。 */
    private static final String ALG_RSA_SHA384 = "http://www.w3.org/2001/04/xmldsig-more#rsa-sha384";

    /** SigAlg URI（RSA-SHA512）。 */
    private static final String ALG_RSA_SHA512 = "http://www.w3.org/2001/04/xmldsig-more#rsa-sha512";

    /** SigAlg URI（RSA-SHA1，老 SP 兼容）。 */
    private static final String ALG_RSA_SHA1 = "http://www.w3.org/2000/09/xmldsig#rsa-sha1";

    private SamlRequestSignatureVerifier() {
    }

    /**
     * 信任分级结果：调用方据此决定已验签放行、未验签降级、无证书拒绝或验签失败拒绝。
     *
     * @author kewen
     * @since 2026-12-16
     */
    enum Outcome {
        /** 无任何签名形态，按未验签处理。 */
        UNVERIFIED,
        /** 有签名且用配置证书验签通过。 */
        VERIFIED,
        /** 有签名但未配置证书，无可信公钥可用。 */
        SIGNED_WITHOUT_CERTIFICATE,
        /** 有签名但验签失败、算法不受支持或签名形态残缺。 */
        VERIFY_FAILED
    }

    /**
     * 按签名形态与配置证书给出信任分级。
     *
     * @param parameters        已解码的请求参数（SAMLRequest、RelayState 与可选 SigAlg/Signature）
     * @param certificate       SP 签名证书；未配置时为空
     * @param xmlSignature      XML 内嵌签名元素；无内嵌签名时为空
     * @return 信任分级结果
     */
    static Outcome evaluate(Map<String, String> parameters, X509Certificate certificate, Signature xmlSignature) {
        boolean querySigned = parameters.containsKey("Signature") || parameters.containsKey("SigAlg");
        boolean xmlSigned = xmlSignature != null;
        if (!querySigned && !xmlSigned) {
            return Outcome.UNVERIFIED;
        }
        if (certificate == null) {
            return Outcome.SIGNED_WITHOUT_CERTIFICATE;
        }
        // 同一请求同时出现 query 签名与 XML 签名属畸形组合，不猜测以哪份为准，直接按验签失败拒绝。
        if (querySigned && xmlSigned) {
            return Outcome.VERIFY_FAILED;
        }
        if (querySigned) {
            return verifyRedirect(parameters, certificate) ? Outcome.VERIFIED : Outcome.VERIFY_FAILED;
        }
        return verifyXml(xmlSignature, certificate) ? Outcome.VERIFIED : Outcome.VERIFY_FAILED;
    }

    /** Redirect 绑定验签：按 SAMLRequest、RelayState（存在时）、SigAlg 顺序以表单编码重建签名原文。 */
    private static boolean verifyRedirect(Map<String, String> parameters, X509Certificate certificate) {
        String samlRequest = parameters.get("SAMLRequest");
        String sigAlg = parameters.get("SigAlg");
        String signatureValue = parameters.get("Signature");
        if (isBlank(samlRequest) || isBlank(sigAlg) || isBlank(signatureValue)) {
            return false;
        }
        String jcaAlgorithm = jcaAlgorithm(sigAlg);
        if (jcaAlgorithm == null) {
            // 不受支持的 SigAlg 在有证书时按验签失败拒绝，不静默降级为未验签。
            return false;
        }
        try {
            // 插件收到的是容器已解码的参数，规范要求签名原文是各参数表单编码后的拼接；
            // RelayState 仅在参数存在时参与，与发送方签名时口径一致。
            StringBuilder content = new StringBuilder();
            content.append("SAMLRequest=").append(URLEncoder.encode(samlRequest, StandardCharsets.UTF_8));
            if (parameters.containsKey("RelayState") && parameters.get("RelayState") != null) {
                content.append("&RelayState=")
                        .append(URLEncoder.encode(parameters.get("RelayState"), StandardCharsets.UTF_8));
            }
            content.append("&SigAlg=").append(URLEncoder.encode(sigAlg, StandardCharsets.UTF_8));
            byte[] signatureBytes = decodeSignature(signatureValue);
            java.security.Signature verifier = java.security.Signature.getInstance(jcaAlgorithm);
            verifier.initVerify(certificate.getPublicKey());
            verifier.update(content.toString().getBytes(StandardCharsets.UTF_8));
            return verifier.verify(signatureBytes);
        } catch (Exception e) {
            return false;
        }
    }

    /** POST 绑定验签：用配置证书构造可信凭据交给 OpenSAML 校验 XML 签名。 */
    private static boolean verifyXml(Signature xmlSignature, X509Certificate certificate) {
        try {
            SignatureValidator.validate(xmlSignature, new BasicX509Credential(certificate));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** 把 SigAlg URI 映射为 JCA 算法名；不受支持时返回空由调用方按验签失败处理。 */
    private static String jcaAlgorithm(String sigAlg) {
        return switch (sigAlg) {
            case ALG_RSA_SHA256 -> "SHA256withRSA";
            case ALG_RSA_SHA384 -> "SHA384withRSA";
            case ALG_RSA_SHA512 -> "SHA512withRSA";
            case ALG_RSA_SHA1 -> "SHA1withRSA";
            default -> null;
        };
    }

    /**
     * 解码 Signature 参数：兼容标准 Base64 与 Base64URL（含无 padding），空白与被容器误转的空格先行归一。
     *
     * @param value 已解码参数中的签名文本
     * @return 签名字节
     */
    private static byte[] decodeSignature(String value) {
        String normalized = value.replace(' ', '+').replaceAll("\\s", "")
                .replace('-', '+').replace('_', '/');
        int padding = (4 - normalized.length() % 4) % 4;
        if (padding > 0) {
            normalized = normalized + "=".repeat(padding);
        }
        return Base64.getDecoder().decode(normalized);
    }

    /** 判断字符串是否为空白。 */
    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
