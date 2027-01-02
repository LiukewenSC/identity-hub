package com.cu.identityhub.crypto.internal.signature;

import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.crypto.internal.common.CryptoTokenFormat;

import java.nio.charset.StandardCharsets;

/**
 * 非对称签名信封编解码：固定 {@code ihs1.<algorithm>.<keyName>.<keyId>.<base64url(signature)>} 五段格式，
 * 全部字符为 URL 非保留字符；并提供信封头重建与签名输入帧构造。
 *
 * <p>只做格式、令牌与编码校验，不持有密钥、不签名或验签；签名输入帧固定为
 * {@code headerBytes || 0x00 || UTF-8(plaintext)}，信封头令牌不含 NUL，分隔无歧义。
 * 任何非法输入都以归一化错误失败关闭，错误消息不包含签名或原文内容。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class SignatureEnvelopeCodec {

    /** 当前非对称签名信封版本标识。 */
    static final String VERSION = "ihs1";

    /** 段分隔符，选择 URL 非保留字符以适配查询参数与页面链接。 */
    static final String SEPARATOR = ".";

    /** 签名输入帧中分隔信封头与原文字节的 NUL 字节。 */
    static final byte HEADER_SEPARATOR = 0x00;

    /** 签名载荷最小长度：至少 1 字节有效签名。 */
    public static final int MIN_SIGNATURE_LENGTH_BYTES = 1;

    private SignatureEnvelopeCodec() {
    }

    /**
     * 拼装签名信封头字符串（不含签名载荷）。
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
     * 把算法、密钥与签名载荷编码为签名信封字符串。
     *
     * @param algorithm 算法标识
     * @param keyName   逻辑密钥名
     * @param keyId     密钥版本标识
     * @param signature 签名字节
     * @return 完整签名信封
     * @throws CryptoException 令牌或签名载荷非法时抛出
     */
    static String encode(String algorithm, String keyName, String keyId, byte[] signature) {
        String header = header(algorithm, keyName, keyId);
        if (signature == null || signature.length < MIN_SIGNATURE_LENGTH_BYTES) {
            throw invalid("signature is empty");
        }
        return header + SEPARATOR + CryptoTokenFormat.encodeBase64Url(signature);
    }

    /**
     * 解析并校验签名信封格式与签名载荷编码。
     *
     * @param envelope 签名信封字符串
     * @return 解析后的签名信封
     * @throws CryptoException 版本、格式、字段或载荷非法时抛出
     */
    static ParsedEnvelope decode(String envelope) {
        if (envelope == null || envelope.isEmpty()) {
            throw invalid("envelope is empty");
        }
        // split 带 -1 保留末尾空段：尾随分隔被截坏时段数仍不对，不会以缺签名段的形状误放行。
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
            throw invalid("signature encoding is invalid");
        }
        byte[] signature;
        try {
            signature = CryptoTokenFormat.decodeBase64Url(parts[4]);
        } catch (IllegalArgumentException e) {
            throw invalid("signature is not valid base64url");
        }
        if (signature.length < MIN_SIGNATURE_LENGTH_BYTES) {
            throw invalid("signature is empty");
        }
        return new ParsedEnvelope(parts[1], parts[2], parts[3], signature);
    }

    /**
     * 构造签名输入帧：信封头 UTF-8 字节、NUL 分隔字节与原文 UTF-8 字节顺序拼接。
     *
     * @param algorithm 算法标识
     * @param keyName   逻辑密钥名
     * @param keyId     密钥版本标识
     * @param plaintext 待签原文
     * @return 签名输入字节
     * @throws CryptoException 信封令牌或原文字节非法时抛出
     */
    static byte[] signingInput(String algorithm, String keyName, String keyId, String plaintext) {
        if (plaintext == null) {
            throw invalid("signing input is invalid");
        }
        byte[] headerBytes = header(algorithm, keyName, keyId).getBytes(StandardCharsets.UTF_8);
        return frame(headerBytes, plaintext.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 以已重建的信封头字节构造签名输入帧。
     *
     * @param headerBytes    信封头 UTF-8 字节
     * @param plaintextBytes 原文 UTF-8 字节
     * @return 签名输入字节
     * @throws CryptoException 帧输入为空或缺失时抛出
     */
    static byte[] signingInput(byte[] headerBytes, byte[] plaintextBytes) {
        if (headerBytes == null || plaintextBytes == null) {
            throw invalid("signing input is invalid");
        }
        return frame(headerBytes, plaintextBytes);
    }

    private static byte[] frame(byte[] headerBytes, byte[] plaintextBytes) {
        // 头令牌字符集不含 NUL，故 NUL 分隔无歧义：原文无论以何字节开头都不会与信封头粘连成另一帧。
        byte[] input = new byte[headerBytes.length + 1 + plaintextBytes.length];
        System.arraycopy(headerBytes, 0, input, 0, headerBytes.length);
        input[headerBytes.length] = HEADER_SEPARATOR;
        System.arraycopy(plaintextBytes, 0, input, headerBytes.length + 1, plaintextBytes.length);
        return input;
    }

    private static CryptoException invalid(String detail) {
        return new CryptoException(CryptoErrors.ENVELOPE_INVALID, detail);
    }

    /**
     * 解析后的签名信封：保存算法、逻辑密钥名、密钥版本与原始签名字节。
     *
     * @param algorithm 算法标识
     * @param keyName   逻辑密钥名
     * @param keyId     密钥版本标识
     * @param signature 算法定义的签名载荷
     * @author kewen
     * @since 2026-12-31
     */
    record ParsedEnvelope(String algorithm, String keyName, String keyId, byte[] signature) {

        /**
         * 返回信封头对应的 UTF-8 字节。
         *
         * @return 信封头字节
         */
        byte[] headerBytes() {
            return SignatureEnvelopeCodec.header(algorithm, keyName, keyId).getBytes(StandardCharsets.UTF_8);
        }

        /**
         * 使用当前信封头与指定原文构造签名输入帧。
         *
         * @param plaintext 待签原文
         * @return 签名输入字节
         */
        byte[] signingInput(String plaintext) {
            return SignatureEnvelopeCodec.signingInput(headerBytes(), plaintext.getBytes(StandardCharsets.UTF_8));
        }
    }
}
