package com.cu.identityhub.host.file.internal.storage;

import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.file.internal.DefaultFileStorageService;
import com.cu.identityhub.host.file.internal.config.FileProperties;
import com.cu.identityhub.host.file.internal.config.FileStorageProvider;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * local 后端契约：以临时目录运行共享契约（仓储为内存实现，后端为真实本地文件）。
 *
 * @author kewen
 * @since 2026-12-15
 */
class LocalFileStorageContractTest extends FileStorageContractTest {

    /** 内存仓储。 */
    private static final InMemoryFileRepository REPOSITORY = new InMemoryFileRepository();

    /** 被测服务。 */
    private static FileStorageService service;

    /** local 后端临时根目录。 */
    @TempDir
    static Path baseDir;

    @BeforeAll
    static void setUp() {
        FileProperties properties = new FileProperties();
        properties.setProvider(FileStorageProvider.LOCAL);
        properties.getLocal().setBasePath(baseDir.toString());
        SnowflakeIdGenerator idGenerator = new SnowflakeIdGenerator(1, 1);
        FileBlobStorageRegistry registry = new FileBlobStorageRegistry(
                properties,
                new DatabaseBlobStorage(REPOSITORY, idGenerator, properties),
                new LocalBlobStorage(baseDir));
        service = new DefaultFileStorageService(
                REPOSITORY, new FilePolicyResolver(properties), registry, idGenerator);
    }

    @Override
    protected FileStorageService service() {
        return service;
    }

    /** 清空内存元数据并删除临时目录内容（保留目录本身）。 */
    @Override
    protected void resetStorage() {
        REPOSITORY.reset();
        try (Stream<Path> walk = Files.walk(baseDir)) {
            walk.filter(Files::isRegularFile).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // 清理尽力而为，单测隔离仍由唯一存储键保证。
                }
            });
        } catch (IOException ignored) {
            // 同上。
        }
    }
}
