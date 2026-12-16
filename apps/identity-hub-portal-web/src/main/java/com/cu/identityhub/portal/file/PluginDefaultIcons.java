package com.cu.identityhub.portal.file;

import com.cu.identityhub.core.image.ImageContentSniffer;
import com.cu.identityhub.host.file.StoredFileView;
import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;

/**
 * 插件默认图读取：按插件 Bean 的类加载器读取其声明的 JAR 资源并嗅探校验。
 *
 * <p>资源缺失或内容不是 png/jpeg/webp 位图时按无默认图返回空，绝不因此抛错阻断展示。</p>
 *
 * @author kewen
 * @since 2026-12-16
 */
public final class PluginDefaultIcons {

    private PluginDefaultIcons() {
    }

    /**
     * 读取插件默认图并组装取流解析结果。
     *
     * @param pluginBean 插件实例（取其类加载器定位 JAR 资源），可为空
     * @param location   默认图资源位置（SPI 声明值），可为空
     * @return 合法默认图的解析结果；无默认图或资源非法时返回空
     */
    public static Optional<ResolvedIconImage> readDefaultIcon(Object pluginBean, String location) {
        if (pluginBean == null || location == null || location.isBlank()) {
            return Optional.empty();
        }
        String path = location.startsWith("/") ? location : "/" + location;
        byte[] bytes;
        try (InputStream input = pluginBean.getClass().getResourceAsStream(path)) {
            if (input == null) {
                return Optional.empty();
            }
            bytes = input.readAllBytes();
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
        Optional<String> contentType = ImageContentSniffer.sniffContentType(bytes);
        if (contentType.isEmpty()) {
            return Optional.empty();
        }
        StoredFileView metadata = new StoredFileView(
                0L, "default-icon.png", contentType.get(), bytes.length,
                ImageContentSniffer.sha256Hex(bytes), "plugin-default", null, "plugin-default", 0L);
        return Optional.of(new ResolvedIconImage(metadata, bytes));
    }
}
