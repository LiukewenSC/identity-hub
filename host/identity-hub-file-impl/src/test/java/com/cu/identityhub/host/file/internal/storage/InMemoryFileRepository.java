package com.cu.identityhub.host.file.internal.storage;

import com.cu.identityhub.host.file.internal.repository.FileMetadata;
import com.cu.identityhub.host.file.internal.repository.FileRepository;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 契约测试用内存文件仓储：只服务 local/s3 后端契约测试，database 后端用真实 MyBatis 仓储。
 *
 * @author kewen
 * @since 2026-12-15
 */
final class InMemoryFileRepository implements FileRepository {

    /** 元数据内存表。 */
    private final ConcurrentMap<Long, FileMetadata> metadataById = new ConcurrentHashMap<>();

    /** 内容内存表（按文件 ID）。 */
    private final ConcurrentMap<Long, byte[]> blobByFileId = new ConcurrentHashMap<>();

    /** 清空全部内存状态。 */
    void reset() {
        metadataById.clear();
        blobByFileId.clear();
    }

    @Override
    public void insertMetadata(FileMetadata metadata) {
        metadataById.put(metadata.id(), metadata);
    }

    @Override
    public Optional<FileMetadata> findById(long fileId) {
        return Optional.ofNullable(metadataById.get(fileId));
    }

    @Override
    public boolean markDeleted(long fileId, long updateTime) {
        FileMetadata current = metadataById.get(fileId);
        if (current == null || current.status() != FileMetadata.STATUS_READY) {
            return false;
        }
        metadataById.put(fileId, new FileMetadata(
                current.id(), current.storageKey(), current.storageProvider(), current.originalName(),
                current.contentType(), current.sizeBytes(), current.sha256(), current.bizType(),
                current.uploadedBy(), FileMetadata.STATUS_DELETED, current.createTime(), updateTime));
        return true;
    }

    @Override
    public void deleteMetadataRow(long fileId) {
        metadataById.remove(fileId);
    }

    @Override
    public void insertBlob(long blobId, long fileId, byte[] content, long createTime) {
        blobByFileId.put(fileId, content);
    }

    @Override
    public Optional<byte[]> findBlob(long fileId) {
        return Optional.ofNullable(blobByFileId.get(fileId));
    }

    @Override
    public void deleteBlob(long fileId) {
        blobByFileId.remove(fileId);
    }
}
