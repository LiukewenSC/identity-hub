package com.cu.identityhub.host.file.internal.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 文件存储启动守卫测试：配置缺失、生产误用 local、s3 配置不完整均拒绝启动。
 *
 * @author kewen
 * @since 2026-12-15
 */
class FileStorageGuardTest {

    @TempDir
    Path tempDir;

    private FileProperties propertiesWith(FileStorageProvider provider) {
        FileProperties properties = new FileProperties();
        properties.setProvider(provider);
        properties.getLocal().setBasePath(tempDir.toString());
        return properties;
    }

    @Test
    void missingProviderIsRejectedWithLegalValues() {
        FileStorageGuard guard = new FileStorageGuard(new FileProperties(), new MockEnvironment());
        assertThatThrownBy(guard::afterPropertiesSet)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("database, local, s3");
    }

    @Test
    void prodProfileRejectsLocalProvider() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        FileStorageGuard guard = new FileStorageGuard(
                propertiesWith(FileStorageProvider.LOCAL), environment);
        assertThatThrownBy(guard::afterPropertiesSet)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must not use identity-hub.file.provider=local");
    }

    @Test
    void s3ProviderRequiresBucketAndCredentials() {
        FileStorageGuard guard = new FileStorageGuard(
                propertiesWith(FileStorageProvider.S3), new MockEnvironment());
        assertThatThrownBy(guard::afterPropertiesSet)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("bucket/access-key/secret-key");
    }

    @Test
    void localProviderWithWritableDirectoryPasses() {
        FileStorageGuard guard = new FileStorageGuard(
                propertiesWith(FileStorageProvider.LOCAL), new MockEnvironment());
        assertThatCode(guard::afterPropertiesSet).doesNotThrowAnyException();
    }

    @Test
    void databaseProviderPassesWithoutBackendConfig() {
        FileStorageGuard guard = new FileStorageGuard(
                propertiesWith(FileStorageProvider.DATABASE), new MockEnvironment());
        assertThatCode(guard::afterPropertiesSet).doesNotThrowAnyException();
    }
}
