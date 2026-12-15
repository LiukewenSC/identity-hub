package com.cu.identityhub.host.file.internal.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 文件存储启动守卫：provider 缺失/非法、生产误用 local、s3 配置不完整或 local 目录不可写时拒绝启动。
 *
 * <p>与缓存装配相同的纪律：显式选择、拒绝启动、绝不静默回退到别的后端。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
public class FileStorageGuard implements InitializingBean {

    /** 文件存储配置。 */
    private final FileProperties properties;

    /** 运行环境，用于判定 prod profile。 */
    private final Environment environment;

    /**
     * 构造启动守卫。
     *
     * @param properties  文件存储配置
     * @param environment 运行环境
     */
    public FileStorageGuard(FileProperties properties, Environment environment) {
        this.properties = properties;
        this.environment = environment;
    }

    /** 执行启动校验，不合法时抛出 {@link IllegalStateException} 拒绝启动。 */
    @Override
    public void afterPropertiesSet() {
        FileStorageProvider provider = properties.getProvider();
        if (provider == null) {
            throw new IllegalStateException(
                    "identity-hub.file.provider is required; must be one of database, local, s3");
        }
        if (provider == FileStorageProvider.LOCAL && environment.acceptsProfiles(Profiles.of("prod"))) {
            throw new IllegalStateException(
                    "Production profile must not use identity-hub.file.provider=local; "
                            + "local file storage is single-instance only, use database or s3");
        }
        if (provider == FileStorageProvider.S3) {
            FileProperties.S3 s3 = properties.getS3();
            if (isBlank(s3.getBucket()) || isBlank(s3.getAccessKey()) || isBlank(s3.getSecretKey())) {
                throw new IllegalStateException(
                        "identity-hub.file.s3.bucket/access-key/secret-key are required when provider=s3");
            }
        }
        if (provider == FileStorageProvider.LOCAL) {
            ensureLocalBaseWritable();
        }
    }

    /** local 后端激活时创建根目录并校验可写，提前暴露部署错误而非等到第一次写入。 */
    private void ensureLocalBaseWritable() {
        try {
            Path base = Path.of(properties.getLocal().getBasePath()).toAbsolutePath().normalize();
            Files.createDirectories(base);
            if (!Files.isWritable(base)) {
                throw new IllegalStateException("identity-hub.file.local.base-path is not writable: " + base);
            }
        } catch (IOException e) {
            throw new IllegalStateException("identity-hub.file.local.base-path cannot be created or is not writable", e);
        }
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
