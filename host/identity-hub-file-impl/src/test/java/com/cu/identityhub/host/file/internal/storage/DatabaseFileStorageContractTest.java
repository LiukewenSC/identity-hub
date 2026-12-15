package com.cu.identityhub.host.file.internal.storage;

import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.file.internal.DefaultFileStorageService;
import com.cu.identityhub.host.file.internal.config.FileProperties;
import com.cu.identityhub.host.file.internal.config.FileStorageProvider;
import com.cu.identityhub.host.file.internal.repository.MybatisFileRepository;
import com.cu.identityhub.host.file.internal.repository.mapper.FileBlobMapper;
import com.cu.identityhub.host.file.internal.repository.mapper.FileObjectMapper;
import com.cu.identityhub.test.support.MybatisTestSupport;
import org.junit.jupiter.api.BeforeAll;

import java.nio.file.Path;

/**
 * database 后端契约：在真实 MySQL 测试 schema 上运行共享契约（真实仓储 + 真实 Blob 表）。
 *
 * @author kewen
 * @since 2026-12-15
 */
class DatabaseFileStorageContractTest extends FileStorageContractTest {

    /** MyBatis 测试上下文。 */
    private static MybatisTestSupport.Context context;

    /** 被测服务。 */
    private static FileStorageService service;

    @BeforeAll
    static void setUp() {
        context = MybatisTestSupport.mysql(FileObjectMapper.class, FileBlobMapper.class);
        MybatisFileRepository repository = new MybatisFileRepository(
                context.mapper(FileObjectMapper.class), context.mapper(FileBlobMapper.class));
        FileProperties properties = new FileProperties();
        properties.setProvider(FileStorageProvider.DATABASE);
        SnowflakeIdGenerator idGenerator = new SnowflakeIdGenerator(3, 3);
        FileBlobStorageRegistry registry = new FileBlobStorageRegistry(
                properties,
                new DatabaseBlobStorage(repository, idGenerator, properties),
                new LocalBlobStorage(Path.of("target", "unused-local-files")));
        service = new DefaultFileStorageService(
                repository, new FilePolicyResolver(properties), registry, idGenerator);
    }

    @Override
    protected FileStorageService service() {
        return service;
    }

    /** 清空文件两表，保持用例隔离。 */
    @Override
    protected void resetStorage() {
        context.jdbcClient().sql("DELETE FROM file_blob").update();
        context.jdbcClient().sql("DELETE FROM file_object").update();
    }
}
