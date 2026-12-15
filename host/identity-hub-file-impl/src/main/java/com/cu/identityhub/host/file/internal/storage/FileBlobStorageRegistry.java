package com.cu.identityhub.host.file.internal.storage;

import com.cu.identityhub.host.file.internal.config.FileProperties;
import com.cu.identityhub.host.file.internal.config.FileStorageProvider;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;

import java.net.URI;

/**
 * 存储适配器注册表：激活后端负责新写入，读取与删除按元数据行的后端分发。
 *
 * <p>s3 客户端懒构建：只有激活后端是 s3 或需要读历史 s3 文件时才创建，
 * 避免纯 database/local 部署为用不到的对象存储付启动与配置成本。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
public class FileBlobStorageRegistry {

    /** 文件存储配置。 */
    private final FileProperties properties;

    /** database 适配器。 */
    private final DatabaseBlobStorage databaseStorage;

    /** local 适配器。 */
    private final LocalBlobStorage localStorage;

    /** s3 适配器，首次使用时懒构建。 */
    private volatile S3BlobStorage s3Storage;

    /**
     * 构造注册表。
     *
     * @param properties      文件存储配置
     * @param databaseStorage database 适配器
     * @param localStorage    local 适配器
     */
    public FileBlobStorageRegistry(FileProperties properties,
                                   DatabaseBlobStorage databaseStorage,
                                   LocalBlobStorage localStorage) {
        this.properties = properties;
        this.databaseStorage = databaseStorage;
        this.localStorage = localStorage;
    }

    /**
     * 当前激活后端（决定新写入去向）。
     *
     * @return 激活后端，配置缺失时由启动守卫先行拦截，这里仍可能返回 null 供防御式处理
     */
    public FileStorageProvider activeProvider() {
        return properties.getProvider();
    }

    /**
     * database 后端硬上限，供写入管线在落盘计数阶段取小裁决。
     *
     * @return database 单文件上限（字节）
     */
    public long databaseMaxSizeBytes() {
        return databaseStorage.maxSizeBytes();
    }

    /**
     * 按后端取适配器（读取/删除按元数据行分发，写入传激活后端）。
     *
     * @param provider 后端，可能为空（历史异常数据）或配置非法
     * @return 对应适配器
     * @throws IllegalStateException 后端不可识别或 s3 配置不完整时抛出
     */
    public BlobStorage adapterFor(FileStorageProvider provider) {
        if (provider == null) {
            throw new IllegalStateException("stored file has no storage provider");
        }
        return switch (provider) {
            case DATABASE -> databaseStorage;
            case LOCAL -> localStorage;
            case S3 -> s3Storage();
        };
    }

    /** 懒构建 s3 适配器（双重检查锁定）。 */
    private S3BlobStorage s3Storage() {
        S3BlobStorage current = s3Storage;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (s3Storage == null) {
                s3Storage = buildS3Storage();
            }
            return s3Storage;
        }
    }

    /**
     * 按配置构建 s3 客户端与适配器；凭据缺失时明确失败而不是匿名访问。
     *
     * @return s3 适配器
     * @throws IllegalStateException s3 配置不完整时抛出
     */
    private S3BlobStorage buildS3Storage() {
        FileProperties.S3 s3 = properties.getS3();
        if (isBlank(s3.getBucket()) || isBlank(s3.getAccessKey()) || isBlank(s3.getSecretKey())) {
            throw new IllegalStateException("s3 storage is not configured: bucket/access-key/secret-key required");
        }
        String region = isBlank(s3.getRegion()) ? "us-east-1" : s3.getRegion();
        boolean customEndpoint = !isBlank(s3.getEndpoint());
        boolean pathStyle = s3.getPathStyleAccess() != null ? s3.getPathStyleAccess() : customEndpoint;
        var builder = S3Client.builder()
                .region(Region.of(region))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(s3.getAccessKey(), s3.getSecretKey())))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(pathStyle)
                        .build());
        if (customEndpoint) {
            builder.endpointOverride(URI.create(s3.getEndpoint()));
        }
        return new S3BlobStorage(builder.build(), s3.getBucket());
    }

    /**
     * 判断字符串是否空白。
     *
     * @param value 待判字符串，可为空
     * @return 空白时为 true
     */
    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
