package com.cu.identityhub.core.file;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;

/**
 * 文件公共工具：classpath 资源读取、位图魔数嗅探与摘要计算。
 *
 * <p>本类只做无框架依赖的纯字节处理（读流、判定、摘要），不涉及存储位置、策略执法与业务归属；
 * 后续各模块共用的文件纯处理能力可继续收纳于此，存储类能力仍归文件域服务。</p>
 *
 * @author kewen
 * @since 2026-12-16
 */
public final class FileUtils {

    private FileUtils() {
    }

    /**
     * 按锚点类的类加载器读取 classpath 资源字节。
     *
     * @param anchorClass 锚点类（取其类加载器定位资源），可为空
     * @param location    资源位置（classpath 相对路径，带前导斜杠亦可），可为空
     * @return 资源字节；锚点或位置为空、资源不存在或读取失败时返回空
     */
    public static Optional<byte[]> readClasspathResource(Class<?> anchorClass, String location) {
        if (anchorClass == null || location == null || location.isBlank()) {
            return Optional.empty();
        }
        String path = location.startsWith("/") ? location : "/" + location;
        try (InputStream input = anchorClass.getResourceAsStream(path)) {
            if (input == null) {
                return Optional.empty();
            }
            return Optional.of(input.readAllBytes());
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    /**
     * 读取 classpath 图片资源并嗅探校验：内容不是 png/jpeg/webp 位图时返回空。
     *
     * @param anchorClass 锚点类（取其类加载器定位资源），可为空
     * @param location    资源位置，可为空
     * @return 合法图片的内容（含字节、嗅探类型与摘要）；无资源或非位图时返回空
     */
    public static Optional<ImageContent> readClasspathImage(Class<?> anchorClass, String location) {
        return readClasspathResource(anchorClass, location)
                .flatMap(bytes -> sniffImageContentType(bytes)
                        .map(contentType -> new ImageContent(
                                bytes, contentType, sha256Hex(bytes))));
    }

    /**
     * 按魔数嗅探位图内容类型：只认字节魔数，不信任任何外部声明的类型。
     *
     * @param bytes 图片字节，可为空
     * @return 命中的内容类型（image/png、image/jpeg 或 image/webp）；不匹配任何位图魔数时返回空
     */
    public static Optional<String> sniffImageContentType(byte[] bytes) {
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
