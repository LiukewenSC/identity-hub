package com.cu.identityhub.host.file.internal.storage;

/**
 * 内容类型嗅探器：只根据字节魔数判定类型，永不采信声明类型与扩展名。
 *
 * <p>无法识别的内容返回 {@code null}，由调用方按「不在允许集合」拒绝；
 * 这样 html/svg 等文本类内容天然被拒，因为它们不在魔数表中。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
public final class ContentTypeSniffer {

    /** PNG 文件头魔数。 */
    private static final byte[] PNG_MAGIC = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

    private ContentTypeSniffer() {
    }

    /**
     * 根据前缀字节判定内容类型。
     *
     * @param prefix 内容前缀字节
     * @param length 有效字节数
     * @return 内容类型（如 {@code image/png}），无法识别时为 null
     */
    public static String sniff(byte[] prefix, int length) {
        if (prefix == null || length <= 0) {
            return null;
        }
        if (startsWith(prefix, length, PNG_MAGIC)) {
            return "image/png";
        }
        if (length >= 3 && (prefix[0] & 0xFF) == 0xFF && (prefix[1] & 0xFF) == 0xD8
                && (prefix[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (length >= 12 && prefix[0] == 'R' && prefix[1] == 'I' && prefix[2] == 'F' && prefix[3] == 'F'
                && prefix[8] == 'W' && prefix[9] == 'E' && prefix[10] == 'B' && prefix[11] == 'P') {
            return "image/webp";
        }
        return null;
    }

    /**
     * 判断前缀字节是否以指定魔数开头。
     *
     * @param prefix 内容前缀字节
     * @param length 有效字节数
     * @param magic  魔数
     * @return 匹配时为 true
     */
    private static boolean startsWith(byte[] prefix, int length, byte[] magic) {
        if (length < magic.length) {
            return false;
        }
        for (int i = 0; i < magic.length; i++) {
            if (prefix[i] != magic[i]) {
                return false;
            }
        }
        return true;
    }
}
