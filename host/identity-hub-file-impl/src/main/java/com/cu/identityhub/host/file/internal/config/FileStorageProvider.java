package com.cu.identityhub.host.file.internal.config;

import java.util.Locale;

/**
 * 文件存储后端选择：配置值与后端实现的对应关系。
 *
 * @author kewen
 * @since 2026-12-15
 */
public enum FileStorageProvider {

    /** MySQL 数据库存储（元数据表 + Blob 表），适合小文件与开发环境。 */
    DATABASE("database"),

    /** 操作系统本地文件目录，仅适合单实例开发与测试。 */
    LOCAL("local"),

    /** S3 兼容对象存储（MinIO/OSS/AWS S3），生产形态。 */
    S3("s3");

    /** 配置中的小写取值。 */
    private final String configValue;

    FileStorageProvider(String configValue) {
        this.configValue = configValue;
    }

    /**
     * 返回配置值。
     *
     * @return 小写配置值
     */
    public String getConfigValue() {
        return configValue;
    }

    /**
     * 按配置值解析后端；配置值非法时返回 null，由启动守卫统一报错。
     *
     * @param raw 配置原始值，可为空
     * @return 对应后端，无法识别时为 null
     */
    public static FileStorageProvider fromConfig(String raw) {
        if (raw == null) {
            return null;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (FileStorageProvider provider : values()) {
            if (provider.configValue.equals(normalized)) {
                return provider;
            }
        }
        return null;
    }
}
