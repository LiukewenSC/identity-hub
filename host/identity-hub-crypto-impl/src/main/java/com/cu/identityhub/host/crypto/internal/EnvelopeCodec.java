package com.cu.identityhub.host.crypto.internal;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.Pattern;

/**
 * 密文信封编解码：固定 {@code ihc1.<algorithm>.<keyName>.<keyId>.<payload>} 五段格式，
 * 全部字符为 URL 非保留字符；信封头同时作为 AEAD 的附加认证数据。
 *
 * <p>只做格式与编码校验，不持有密钥、不解密；任何非法输入都以归一化错误失败关闭，
 * 错误消息不包含密文或载荷内容。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class EnvelopeCodec {

    /** 当前信封版本标识。 */
    static final String VERSION = "ihc1";

    /** 段分隔符，选择 URL 非保留字符以适配查询参数与页面链接。 */
    static final String SEPARATOR = ".";

    /** 算法、逻辑密钥名与密钥版本的合法字符集。 */
    private static final Pattern TOKEN_PATTERN = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    /** Base64URL 无填充载荷的合法字符集。 */
    private static final Pattern PAYLOAD_PATTERN = Pattern.compile("[A-Za-z0-9_-]+");

    /** AES-GCM IV 长度（字节）。 */
    public static final int IV_LENGTH_BYTES = 12;

    /** AES-GCM 认证标签长度（字节）。 */
    public static final int TAG_LENGTH_BYTES = 16;

    /** 载荷最小长度：IV + 至少 1 字节密文 + 认证标签。 */
    public static final int MIN_PAYLOAD_LENGTH_BYTES = IV_LENGTH_BYTES + TAG_LENGTH_BYTES + 1;

    private EnvelopeCodec() {
    }

    /**
     * 判断算法、逻辑密钥名或密钥版本是否为合法令牌。
     *
     * @param value 待校验文本
     * @return 非空且仅含允许字符时返回 true
     */
    public static boolean isValidToken(String value) {
        return value != null && TOKEN_PATTERN.matcher(value).matches();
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
        if (!isValidToken(algorithm) || !isValidToken(keyName) || !isValidToken(keyId)) {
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
        return header + SEPARATOR + Base64.getUrlEncoder().withoutPadding().encodeToString(payload);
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
        String[] parts = envelope.split("\\.", -1);
        if (parts.length != 5) {
            throw invalid("envelope must contain five segments");
        }
        if (!VERSION.equals(parts[0])) {
            throw invalid("unsupported envelope version");
        }
        if (!isValidToken(parts[1]) || !isValidToken(parts[2]) || !isValidToken(parts[3])) {
            throw invalid("envelope token is invalid");
        }
        if (!PAYLOAD_PATTERN.matcher(parts[4]).matches()) {
            throw invalid("payload encoding is invalid");
        }
        byte[] payload;
        try {
            payload = Base64.getUrlDecoder().decode(parts[4]);
        } catch (IllegalArgumentException e) {
            throw invalid("payload is not valid base64url");
        }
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
            return header(algorithm, keyName, keyId).getBytes(StandardCharsets.UTF_8);
        }
    }
}
