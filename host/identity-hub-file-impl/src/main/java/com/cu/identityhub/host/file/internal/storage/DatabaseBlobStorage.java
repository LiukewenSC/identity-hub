package com.cu.identityhub.host.file.internal.storage;

import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.host.file.internal.config.FileProperties;
import com.cu.identityhub.host.file.internal.repository.FileRepository;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

/**
 * database 后端：内容存入 file_blob 表，只适合策略上限内的小文件。
 *
 * <p>内容行用文件 ID 关联（不用存储键），因为大对象表按存储键查没有业务价值，
 * 且文件 ID 是服务写入阶段已经生成的稳定标识。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
public class DatabaseBlobStorage implements BlobStorage {

    /** 文件仓储。 */
    private final FileRepository repository;

    /** Blob 行 ID 生成器。 */
    private final SnowflakeIdGenerator idGenerator;

    /** database 后端硬上限（字节）。 */
    private final long maxSizeBytes;

    /**
     * 构造 database 适配器。
     *
     * @param repository  文件仓储
     * @param idGenerator 雪花 ID 生成器
     * @param properties  文件存储配置
     */
    public DatabaseBlobStorage(FileRepository repository, SnowflakeIdGenerator idGenerator, FileProperties properties) {
        this.repository = repository;
        this.idGenerator = idGenerator;
        this.maxSizeBytes = properties.getDatabase().getMaxSizeBytes();
    }

    /** database 后端是否能承载给定大小的内容（服务层据此取小裁决）。 */
    public long maxSizeBytes() {
        return maxSizeBytes;
    }

    /** 把临时文件整载写入 file_blob 内容行。 */
    @Override
    public void put(long fileId, String storageKey, Path contentFile, String contentType) throws IOException {
        long size = Files.size(contentFile);
        if (size > maxSizeBytes) {
            throw new IOException("file exceeds database storage limit");
        }
        byte[] content = Files.readAllBytes(contentFile);
        repository.insertBlob(idGenerator.nextId(), fileId, content, Instant.now().toEpochMilli());
    }

    /** 读取 file_blob 内容行并以字节流返回。 */
    @Override
    public InputStream open(long fileId, String storageKey) throws IOException {
        byte[] content = repository.findBlob(fileId)
                .orElseThrow(() -> new IOException("stored content missing"));
        return new ByteArrayInputStream(content);
    }

    /** 删除 file_blob 内容行。 */
    @Override
    public void delete(long fileId, String storageKey) {
        repository.deleteBlob(fileId);
    }
}
