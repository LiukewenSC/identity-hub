package com.cu.identityhub.admin.file;

import com.cu.identityhub.core.file.FileUtils;
import com.cu.identityhub.core.file.ImageContent;
import com.cu.identityhub.host.file.StoredFileView;
import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.authentication.core.AuthenticationPlugin;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 管理端插件默认图适配：公共读流与嗅探在共享内核 FileUtils，本类只组装管理端取流视图。
 *
 * <p>默认图是打包在插件 JAR 内的只读 classpath 资源，进程生命周期内不变，故按
 * 插件标识 + 资源位置进程内缓存字节与摘要（含内容类型），同一进程只实际读一次资源；
 * 无图（含资源缺失/非法）结果同样缓存，避免每次图标请求都重复定位与嗅探资源。</p>
 *
 * @author kewen
 * @since 2026-12-16
 */
public final class PluginDefaultIcons {

    /** 默认图进程内缓存：键为插件标识 + 资源位置，值为读到的图片（含字节、类型与摘要），空结果表示无合法默认图。 */
    private static final ConcurrentHashMap<String, Optional<ImageContent>> CACHE = new ConcurrentHashMap<>();

    private PluginDefaultIcons() {
    }

    /**
     * 读取插件默认图并组装取流解析结果（命中进程内缓存，不重复读资源）。
     *
     * @param pluginBean 插件实例（取其类加载器定位 JAR 资源），可为空
     * @param location   默认图资源位置（SPI 声明值），可为空
     * @return 合法默认图的解析结果；无默认图或资源非法时返回空
     */
    public static Optional<ResolvedIconImage> readDefaultIcon(Object pluginBean, String location) {
        if (pluginBean == null) {
            return Optional.empty();
        }
        String cacheKey = cacheKey(pluginBean, location);
        Optional<ImageContent> cached = CACHE.computeIfAbsent(cacheKey,
                key -> FileUtils.readClasspathImage(pluginBean.getClass(), location));
        return cached.map(PluginDefaultIcons::toResolved);
    }

    /**
     * 缓存键：插件标识 + 资源位置。已知应用/认证插件取 SPI 插件标识；
     * 未知类型或标识读取异常时回退插件实现类名，保证不同插件的同名位置资源不会串图。
     */
    private static String cacheKey(Object pluginBean, String location) {
        String pluginId = null;
        try {
            if (pluginBean instanceof ApplicationPlugin plugin) {
                pluginId = plugin.applicationPluginId();
            } else if (pluginBean instanceof AuthenticationPlugin plugin) {
                pluginId = plugin.authenticationPluginId();
            }
        } catch (RuntimeException e) {
            // 标识读取失败只影响缓存键选择，回退类名定位同一资源，不影响取图本身。
            pluginId = null;
        }
        String identity = pluginId != null && !pluginId.isBlank()
                ? pluginId : pluginBean.getClass().getName();
        return identity + '\0' + location;
    }

    /** 把内核读到的图片内容组装为带合成元数据的解析结果（响应头取其类型与摘要）。缓存字节复制后交付，防调用方改动污染缓存。 */
    private static ResolvedIconImage toResolved(ImageContent image) {
        byte[] content = image.content() == null ? new byte[0] : image.content().clone();
        StoredFileView metadata = new StoredFileView(
                0L, "default-icon.png", image.contentType(), content.length,
                image.sha256Hex(), "plugin-default", null, "plugin-default", 0L);
        return new ResolvedIconImage(metadata, content);
    }
}
