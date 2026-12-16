package com.cu.identityhub.admin.file;

import com.cu.identityhub.core.file.FileUtils;
import com.cu.identityhub.core.file.ImageContent;
import com.cu.identityhub.host.file.StoredFileView;
import java.util.Optional;

/**
 * 管理端插件默认图适配：公共读流与嗅探在共享内核 FileUtils，本类只组装管理端取流视图。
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
        if (pluginBean == null) {
            return Optional.empty();
        }
        return FileUtils.readClasspathImage(pluginBean.getClass(), location)
                .map(PluginDefaultIcons::toResolved);
    }

    /** 把内核读到的图片内容组装为带合成元数据的解析结果（响应头取其类型与摘要）。 */
    private static ResolvedIconImage toResolved(ImageContent image) {
        StoredFileView metadata = new StoredFileView(
                0L, "default-icon.png", image.contentType(), image.content().length,
                image.sha256Hex(), "plugin-default", null, "plugin-default", 0L);
        return new ResolvedIconImage(metadata, image.content());
    }
}
