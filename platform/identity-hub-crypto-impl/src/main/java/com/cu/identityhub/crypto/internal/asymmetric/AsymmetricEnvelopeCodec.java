package com.cu.identityhub.crypto.internal.asymmetric;

import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.crypto.internal.common.CryptoTokenFormat;

import java.nio.charset.StandardCharsets;

/**
 * 非对称密文信封编解码：固定 {@code iha1.<algorithm>.<keyName>.<keyId>.<payload>} 五段格式，
 * 全部字符为 URL 非保留字符；信封头同时作为算法完整性绑定的上下文。
 *
 * <p>只做格式与编码校验，不持有密钥、不解密；具体载荷长度与结构由算法提供者校验。
 * 任何非法输入都以归一化错误失败关闭，错误消息不包含密文或载荷内容。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class AsymmetricEnvelopeCodec {

    /** 当前非对称信封版本标识。 */
    static final String VERSION = "iha1";

    /** 段分隔符，选择 URL 非保留字符以适配查询参数与页面链接。 */
    static final String SEPARATOR = ".";

    /** 载荷最小长度：至少 1 字节有效密文。 */
    public static final int MIN_PAYLOAD_LENGTH_BYTES = 1;

    private AsymmetricEnvelopeCodec() {
    }

    /**
     * 拼装非对称信封头字符串（不含载荷）。
     *
     * @param algorithm 算法标识
     * @param keyName   逻辑密钥名
     * @param keyId     密钥版本标识
     * @return 信封头
     * @throws CryptoException 任一段非法时抛出
     */
    static String header(String algorithm, String keyName, String keyId) {
        if (!CryptoTokenFormat.isValidToken(algorithm)
                || !CryptoTokenFormat.isValidToken(keyName)
                || !CryptoTokenFormat.isValidToken(keyId)) {
            throw invalid("envelope token is invalid");
        }
        return VERSION + SEPARATOR + algorithm + SEPARATOR + keyName + SEPARATOR + keyId;
    }

    /**
     * 把算法、密钥与载荷编码为非对称信封字符串。
     *
     * @param algorithm 算法标识
     * @param keyName   逻辑密钥名
     * @param keyId     密钥版本标识
     * @param payload   算法定义的密文载荷
     * @return 完整信封
     * @throws CryptoException 令牌或载荷非法时抛出
     */
    static String encode(String algorithm, String keyName, String keyId, byte[] payload) {
        String header = header(algorithm, keyName, keyId);
        if (payload == null || payload.length < MIN_PAYLOAD_LENGTH_BYTES) {
            throw invalid("payload is empty");
        }
        return header + SEPARATOR + CryptoTokenFormat.encodeBase64Url(payload);
    }

    /**
     * 解析并校验非对称信封格式与载荷编码。
     *
     * @param envelope 信封字符串
     * @return 解析后的信封
     * @throws CryptoException 版本、格式、字段或载荷非法时抛出
     */
    static ParsedEnvelope decode(String envelope) {
        if (envelope == null || envelope.isEmpty()) {
            throw invalid("envelope is empty");
        }
        // split 带 -1 保留末尾空段：截坏的尾随分隔不会把段数缩减成貌似合法的五段。
        String[] parts = envelope.split("\\.", -1);
        if (parts.length != 5) {
            throw invalid("envelope must contain five segments");
        }
        if (!VERSION.equals(parts[0])) {
            throw invalid("unsupported envelope version");
        }
        if (!CryptoTokenFormat.isValidToken(parts[1])
                || !CryptoTokenFormat.isValidToken(parts[2])
                || !CryptoTokenFormat.isValidToken(parts[3])) {
            throw invalid("envelope token is invalid");
        }
        if (!CryptoTokenFormat.isValidBase64Url(parts[4])) {
            throw invalid("payload encoding is invalid");
        }
        byte[] payload;
        try {
            payload = CryptoTokenFormat.decodeBase64Url(parts[4]);
        } catch (IllegalArgumentException e) {
            throw invalid("payload is not valid base64url");
        }
        if (payload.length < MIN_PAYLOAD_LENGTH_BYTES) {
            throw invalid("payload is empty");
        }
        return new ParsedEnvelope(parts[1], parts[2], parts[3], payload);
    }

    private static CryptoException invalid(String detail) {
        return new CryptoException(CryptoErrors.ENVELOPE_INVALID, detail);
    }

    /**
     * 解析后的非对称信封：保存算法、逻辑密钥名、密钥版本与原始载荷。
     *
     * @param algorithm 算法标识
     * @param keyName   逻辑密钥名
     * @param keyId     密钥版本标识
     * @param payload   算法定义的密文载荷
     * @author kewen
     * @since 2026-12-31
     */
    record ParsedEnvelope(String algorithm, String keyName, String keyId, byte[] payload) {

        /**
         * 返回信封头对应的绑定上下文字节。
         *
         * @return 信封头 UTF-8 字节
         */
        byte[] aad() {
            // 绑定上下文不截取原串而由已校验分段重建，保证与加密侧 header() 完全相同，
            // 信封头任一段被改都会连带让 OAEP label / SM2 上下文校验失败。
            return header(algorithm, keyName, keyId).getBytes(StandardCharsets.UTF_8);
        }
    }
}
