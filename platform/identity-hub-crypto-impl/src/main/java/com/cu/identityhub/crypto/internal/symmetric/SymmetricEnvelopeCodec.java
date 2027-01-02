package com.cu.identityhub.crypto.internal.symmetric;

import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.crypto.internal.common.CryptoTokenFormat;

import java.nio.charset.StandardCharsets;

/**
 * 对称密文信封编解码：固定 {@code ihc1.<algorithm>.<keyName>.<keyId>.<payload>} 五段格式，
 * 全部字符为 URL 非保留字符；信封头同时作为 AEAD 的附加认证数据。
 *
 * <p>只做格式与编码校验，不持有密钥、不解密；任何非法输入都以归一化错误失败关闭，
 * 错误消息不包含密文或载荷内容。非对称信封使用独立的编解码器与版本语义。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class SymmetricEnvelopeCodec {

    /** 当前信封版本标识。 */
    static final String VERSION = "ihc1";

    /** 段分隔符，选择 URL 非保留字符以适配查询参数与页面链接。 */
    static final String SEPARATOR = ".";

    /** AES-GCM IV 长度（字节）。 */
    public static final int IV_LENGTH_BYTES = 12;

    /** AES-GCM 认证标签长度（字节）。 */
    public static final int TAG_LENGTH_BYTES = 16;

    /** 载荷最小长度：IV + 至少 1 字节密文 + 认证标签。 */
    public static final int MIN_PAYLOAD_LENGTH_BYTES = IV_LENGTH_BYTES + TAG_LENGTH_BYTES + 1;

    private SymmetricEnvelopeCodec() {
    }

    /**
     * 拼装信封头字符串（不含载荷）。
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
     * 把算法、密钥与载荷编码为信封字符串。
     *
     * @param algorithm 算法标识
     * @param keyName   逻辑密钥名
     * @param keyId     密钥版本标识
     * @param payload   IV || 密文 || 认证标签
     * @return 完整信封
     * @throws CryptoException 令牌或载荷非法时抛出
     */
    static String encode(String algorithm, String keyName, String keyId, byte[] payload) {
        String header = header(algorithm, keyName, keyId);
        if (payload == null || payload.length < MIN_PAYLOAD_LENGTH_BYTES) {
            throw invalid("payload is too short");
        }
        return header + SEPARATOR + CryptoTokenFormat.encodeBase64Url(payload);
    }

    /**
     * 解析并校验信封格式与载荷编码。
     *
     * @param envelope 信封字符串
     * @return 解析后的信封
     * @throws CryptoException 版本、格式、字段或载荷非法时抛出
     */
    static ParsedEnvelope decode(String envelope) {
        if (envelope == null || envelope.isEmpty()) {
            throw invalid("envelope is empty");
        }
        // split 带 -1 保留末尾空段：信封尾随分隔已被截坏时段数仍不对，避免被当成合法五段悄悄放行。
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
        // 最短载荷门槛保证 IV 与标签之外至少还有一字节密文，纯头无正文的载荷在此即失败关闭。
        if (payload.length < MIN_PAYLOAD_LENGTH_BYTES) {
            throw invalid("payload is too short");
        }
        return new ParsedEnvelope(parts[1], parts[2], parts[3], payload);
    }

    private static CryptoException invalid(String detail) {
        return new CryptoException(CryptoErrors.ENVELOPE_INVALID, detail);
    }

    /**
     * 解析后的信封：保存算法、逻辑密钥名、密钥版本与原始载荷（IV || 密文 || 标签）。
     *
     * @param algorithm 算法标识
     * @param keyName   逻辑密钥名
     * @param keyId     密钥版本标识
     * @param payload   IV || 密文 || 认证标签
     * @author kewen
     * @since 2026-12-30
     */
    record ParsedEnvelope(String algorithm, String keyName, String keyId, byte[] payload) {

        /**
         * 返回信封头对应的 AAD 字节。
         *
         * @return 信封头 UTF-8 字节
         */
        byte[] aad() {
            // AAD 不截取原信封串、而由已校验分段重建，确保与加密侧 header() 字节级一致，
            // 原串的任何格式漂移（如多余空格）都不会被当成另一份可用的认证数据。
            return header(algorithm, keyName, keyId).getBytes(StandardCharsets.UTF_8);
        }
    }
}
