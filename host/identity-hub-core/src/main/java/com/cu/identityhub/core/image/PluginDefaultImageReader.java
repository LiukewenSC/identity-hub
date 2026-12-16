package com.cu.identityhub.core.image;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;

/**
 * 插件默认图读取：按插件 Bean 的类加载器读取其声明的 JAR 资源并嗅探校验。
 *
 * <p>资源缺失或内容不是 png/jpeg/webp 位图时按无默认图返回空，绝不抛错阻断调用方展示。</p>
 *
 * @author kewen
 * @since 2026-12-16
 */
public final class PluginDefaultImageReader {

    private PluginDefaultImageReader() {
    }

    /**
     * 读取插件默认图。
     *
     * @param pluginBean 插件实例（取其类加载器定位 JAR 资源），可为空
     * @param location   默认图资源位置（SPI 声明值），可为空
     * @return 合法默认图（含字节、嗅探类型与摘要）；无默认图或资源非法时返回空
     */
    public static Optional<PluginDefaultImage> readDefaultImage(Object pluginBean, String location) {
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
        return ImageContentSniffer.sniffContentType(bytes)
                .map(contentType -> new PluginDefaultImage(
                        bytes, contentType, ImageContentSniffer.sha256Hex(bytes)));
    }
}
