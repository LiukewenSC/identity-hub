package com.cu.identityhub.crypto.internal.common;

import java.util.Base64;
import java.util.regex.Pattern;

/**
 * 跨加密算法共享的纯文本格式约定：信封令牌字符集与无填充 Base64URL 载荷编码。
 *
 * <p>只做格式校验与编解码，不持有密钥、不解析信封结构，也不感知对称或非对称算法；
 * 对称与非对称信封编解码均可复用本工具。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class CryptoTokenFormat {

    /** 算法、逻辑密钥名与密钥版本的合法字符集：故意排除信封分隔符 '.' 与其它 URL 保留字符，
     *  且限长 64，防止超长令牌撑大信封头或混入分隔语义；签名帧的 NUL 分隔无歧义也依赖此字符集。 */
    private static final Pattern TOKEN_PATTERN = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    /** Base64URL 无填充载荷的合法字符集。 */
    private static final Pattern BASE64URL_PATTERN = Pattern.compile("[A-Za-z0-9_-]+");

    private CryptoTokenFormat() {
    }

    /**
     * 判断算法、逻辑密钥名或密钥版本是否为合法令牌。
     *
     * @param value 待校验文本
     * @return 非空且仅含允许字符且长度不超过 64 时返回 true
     */
    public static boolean isValidToken(String value) {
        return value != null && TOKEN_PATTERN.matcher(value).matches();
    }

    /**
     * 判断文本是否为合法的无填充 Base64URL 字符串。
     *
     * @param value 待校验文本
     * @return 非空且仅含 Base64URL 字符时返回 true
     */
    public static boolean isValidBase64Url(String value) {
        return value != null && BASE64URL_PATTERN.matcher(value).matches();
    }

    /**
     * 将字节编码为无填充 Base64URL 字符串。
     *
     * @param bytes 原始字节
     * @return Base64URL 文本
     * @throws IllegalArgumentException 输入为 null 时抛出
     */
    public static String encodeBase64Url(byte[] bytes) {
        if (bytes == null) {
            throw new IllegalArgumentException("bytes must not be null");
        }
        // 必须去填充：'=' 在 URL 查询串中需转义，去填充使信封可原样进链接与回调参数。
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * 解码无填充 Base64URL 字符串。
     *
     * @param text Base64URL 文本
     * @return 原始字节
     * @throws IllegalArgumentException 文本为 null 或不是合法 Base64URL 时抛出
     */
    public static byte[] decodeBase64Url(String text) {
        if (text == null) {
            throw new IllegalArgumentException("text must not be null");
        }
        return Base64.getUrlDecoder().decode(text);
    }
}
