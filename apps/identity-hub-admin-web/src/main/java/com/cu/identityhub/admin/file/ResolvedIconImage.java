package com.cu.identityhub.admin.file;

import com.cu.identityhub.host.file.StoredFileView;

/**
 * 管理端图片取流的解析结果：自定义图走文件服务取流，插件默认图携带内存字节。
 *
 * @param metadata          响应头来源（内容类型与 ETag 摘要）；插件默认图为合成视图
 * @param pluginDefaultBytes 插件默认图字节；为自定义图时为空，须按元数据文件 ID 取流
 * @author kewen
 * @since 2026-12-16
 */
public record ResolvedIconImage(StoredFileView metadata, byte[] pluginDefaultBytes) {

    /**
     * 是否为插件默认图（内存字节直接写出，不经文件服务）。
     *
     * @return 携带默认图字节时返回 true
     */
    public boolean isPluginDefault() {
        return pluginDefaultBytes != null;
    }
}
