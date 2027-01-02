package com.cu.identityhub.crypto.internal.hybrid;

import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.crypto.internal.common.CryptoTokenFormat;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * 混合密文信封编解码：固定 {@code ihh1.<wrapAlgorithm>.<contentAlgorithm>.<keyName>.<keyId>.<payload>}
 * 五段格式，全部字符为 URL 非保留字符；载荷布局为
 * {@code uint16 大端 wrappedLen || wrappedDEK || 对称载荷(IV || 密文 || 认证标签)}。
 *
 * <p>只做格式、令牌、Base64URL 与载荷切分校验，不持有密钥、不解密；具体封装与内容算法
 * 载荷结构由各算法提供者校验。任何非法输入都以归一化错误失败关闭，错误消息不包含密文或载荷内容。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class HybridEnvelopeCodec {

    /** 当前混合信封版本标识。 */
    static final String VERSION = "ihh1";

    /** 段分隔符，选择 URL 非保留字符以适配查询参数与页面链接。 */
    static final String SEPARATOR = ".";

    /** 载荷中 wrappedDEK 长度前缀的字节数。 */
    public static final int LENGTH_PREFIX_BYTES = 2;

    /** wrappedDEK 允许的最大长度（字节），由 16 位长度前缀决定。 */
    public static final int MAX_WRAPPED_DEK_LENGTH_BYTES = 0xFFFF;

    /** 对称载荷最小长度：至少 1 字节有效对称密文。 */
    public static final int MIN_SYMMETRIC_PAYLOAD_LENGTH_BYTES = 1;

    private HybridEnvelopeCodec() {
    }

    /**
     * 拼装混合信封头字符串（不含载荷）。
     *
     * @param wrapAlgorithm    封装算法标识
     * @param contentAlgorithm 内容算法标识
     * @param keyName          逻辑密钥名
     * @param keyId            密钥版本标识
     * @return 信封头
     * @throws CryptoException 任一段非法时抛出
     */
    static String header(String wrapAlgorithm, String contentAlgorithm, String keyName, String keyId) {
        if (!CryptoTokenFormat.isValidToken(wrapAlgorithm)
                || !CryptoTokenFormat.isValidToken(contentAlgorithm)
                || !CryptoTokenFormat.isValidToken(keyName)
                || !CryptoTokenFormat.isValidToken(keyId)) {
            throw invalid("envelope token is invalid");
        }
        return VERSION + SEPARATOR + wrapAlgorithm + SEPARATOR + contentAlgorithm
                + SEPARATOR + keyName + SEPARATOR + keyId;
    }

    /**
     * 把算法、密钥与载荷编码为混合信封字符串。
     *
     * @param wrapAlgorithm    封装算法标识
     * @param contentAlgorithm 内容算法标识
     * @param keyName          逻辑密钥名
     * @param keyId            密钥版本标识
     * @param wrappedDek       封装后的 DEK 字节
     * @param symmetricPayload 对称认证加密输出（IV || 密文 || 认证标签）
     * @return 完整混合信封
     * @throws CryptoException 令牌、wrappedDEK 或对称载荷非法时抛出
     */
    static String encode(String wrapAlgorithm, String contentAlgorithm, String keyName, String keyId,
                         byte[] wrappedDek, byte[] symmetricPayload) {
        String header = header(wrapAlgorithm, contentAlgorithm, keyName, keyId);
        if (wrappedDek == null || wrappedDek.length == 0
                || wrappedDek.length > MAX_WRAPPED_DEK_LENGTH_BYTES) {
            throw invalid("wrapped data key length is invalid");
        }
        if (symmetricPayload == null || symmetricPayload.length < MIN_SYMMETRIC_PAYLOAD_LENGTH_BYTES) {
            throw invalid("symmetric payload is empty");
        }
        byte[] payload = new byte[LENGTH_PREFIX_BYTES + wrappedDek.length + symmetricPayload.length];
        // wrappedDEK 长度随封装算法变化（RSA 256 字节、SM2 另一长度），故用固定 2 字节大端前缀切分，
        // 解密侧无需预知算法即可先切出 DEK 再交内容算法解密。
        payload[0] = (byte) ((wrappedDek.length >>> 8) & 0xFF);
        payload[1] = (byte) (wrappedDek.length & 0xFF);
        System.arraycopy(wrappedDek, 0, payload, LENGTH_PREFIX_BYTES, wrappedDek.length);
        System.arraycopy(symmetricPayload, 0, payload, LENGTH_PREFIX_BYTES + wrappedDek.length,
                symmetricPayload.length);
        return header + SEPARATOR + CryptoTokenFormat.encodeBase64Url(payload);
    }

    /**
     * 解析并校验混合信封格式、令牌、Base64URL 与载荷切分。
     *
     * @param envelope 混合信封字符串
     * @return 解析后的混合信封
     * @throws CryptoException 版本、格式、字段、载荷或长度前缀非法时抛出
     */
    static ParsedEnvelope decode(String envelope) {
        if (envelope == null || envelope.isEmpty()) {
            throw invalid("envelope is empty");
        }
        // split 带 -1 保留末尾空段：六段混合格式尾随分隔被截坏时仍按段数不对失败，不静默放行。
        String[] parts = envelope.split("\\.", -1);
        if (parts.length != 6) {
            throw invalid("envelope must contain six segments");
        }
        if (!VERSION.equals(parts[0])) {
            throw invalid("unsupported envelope version");
        }
        if (!CryptoTokenFormat.isValidToken(parts[1])
                || !CryptoTokenFormat.isValidToken(parts[2])
                || !CryptoTokenFormat.isValidToken(parts[3])
                || !CryptoTokenFormat.isValidToken(parts[4])) {
            throw invalid("envelope token is invalid");
        }
        if (!CryptoTokenFormat.isValidBase64Url(parts[5])) {
            throw invalid("payload encoding is invalid");
        }
        byte[] payload;
        try {
            payload = CryptoTokenFormat.decodeBase64Url(parts[5]);
        } catch (IllegalArgumentException e) {
            throw invalid("payload is not valid base64url");
        }
        if (payload.length < LENGTH_PREFIX_BYTES + 1 + MIN_SYMMETRIC_PAYLOAD_LENGTH_BYTES) {
            throw invalid("payload is too short");
        }
        // 长度前缀是不可信输入：先判非零再判不越界后才切分，防止伪造大长度把正文切空或越界读。
        int wrappedLength = ((payload[0] & 0xFF) << 8) | (payload[1] & 0xFF);
        if (wrappedLength == 0) {
            throw invalid("wrapped data key length is invalid");
        }
        if (payload.length < LENGTH_PREFIX_BYTES + wrappedLength + MIN_SYMMETRIC_PAYLOAD_LENGTH_BYTES) {
            throw invalid("wrapped data key exceeds payload");
        }
        byte[] wrappedDek = Arrays.copyOfRange(payload, LENGTH_PREFIX_BYTES,
                LENGTH_PREFIX_BYTES + wrappedLength);
        byte[] symmetricPayload = Arrays.copyOfRange(payload,
                LENGTH_PREFIX_BYTES + wrappedLength, payload.length);
        return new ParsedEnvelope(parts[1], parts[2], parts[3], parts[4], wrappedDek, symmetricPayload);
    }

    private static CryptoException invalid(String detail) {
        return new CryptoException(CryptoErrors.ENVELOPE_INVALID, detail);
    }

    /**
     * 解析后的混合信封：保存封装算法、内容算法、逻辑密钥名、密钥版本、封装 DEK 与对称载荷。
     *
     * @param wrapAlgorithm    封装算法标识
     * @param contentAlgorithm 内容算法标识
     * @param keyName          逻辑密钥名
     * @param keyId            密钥版本标识
     * @param wrappedDek       封装后的 DEK 字节
     * @param symmetricPayload 对称认证加密输出（IV || 密文 || 认证标签）
     * @author kewen
     * @since 2026-12-31
     */
    record ParsedEnvelope(String wrapAlgorithm, String contentAlgorithm, String keyName, String keyId,
                          byte[] wrappedDek, byte[] symmetricPayload) {

        /**
         * 返回信封头对应的 UTF-8 字节，用于封装绑定与内容 AEAD 附加认证数据。
         *
         * @return 信封头字节
         */
        byte[] headerBytes() {
            return header(wrapAlgorithm, contentAlgorithm, keyName, keyId).getBytes(StandardCharsets.UTF_8);
        }
    }
}
