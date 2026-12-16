package com.cu.identityhub.core.image;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;

/**
 * 位图内容嗅探与摘要：只按字节魔数判定 png/jpeg/webp，不信任任何外部声明的类型。
 *
 * <p>供插件默认图与业务图标的宿主取流方共用同一套判定口径；判定之外的存储与策略执法仍归文件域。</p>
 *
 * @author kewen
 * @since 2026-12-16
 */
public final class ImageContentSniffer {

    private ImageContentSniffer() {
    }

    /**
     * 按魔数嗅探位图内容类型。
     *
     * @param bytes 图片字节，可为空
     * @return 命中的内容类型（image/png、image/jpeg 或 image/webp）；不匹配任何位图魔数时返回空
     */
    public static Optional<String> sniffContentType(byte[] bytes) {
        if (bytes == null) {
            return Optional.empty();
        }
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47
                && bytes[4] == 0x0D && bytes[5] == 0x0A && bytes[6] == 0x1A && bytes[7] == 0x0A) {
            return Optional.of("image/png");
        }
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return Optional.of("image/jpeg");
        }
        if (bytes.length >= 12
                && bytes[0] == 0x52 && bytes[1] == 0x49 && bytes[2] == 0x46 && bytes[3] == 0x46
                && bytes[8] == 0x57 && bytes[9] == 0x45 && bytes[10] == 0x42 && bytes[11] == 0x50) {
            return Optional.of("image/webp");
        }
        return Optional.empty();
    }

    /**
     * 计算字节内容的 sha256 十六进制摘要（小写）。
     *
     * @param bytes 内容字节，可为空（按空字节处理）
     * @return 64 位十六进制摘要
     * @throws IllegalStateException JDK 缺失 SHA-256 算法时抛出（按必备算法故障处理）
     */
    public static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(bytes == null ? new byte[0] : bytes);
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 是 JDK 必备算法，不可能缺失；走到这里按基础设施故障处理。
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
