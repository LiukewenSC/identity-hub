package com.cu.identityhub.host.file.internal.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cu.identityhub.host.file.internal.entity.FileBlobEntity;
import com.cu.identityhub.host.file.internal.entity.FileObjectEntity;
import com.cu.identityhub.host.file.internal.repository.mapper.FileBlobMapper;
import com.cu.identityhub.host.file.internal.repository.mapper.FileObjectMapper;

import java.util.Optional;

/**
 * MyBatis 文件仓储实现：Entity 与 Mapper 只在本类出现。
 *
 * @author kewen
 * @since 2026-12-15
 */
public class MybatisFileRepository implements FileRepository {

    /** file_object Mapper。 */
    private final FileObjectMapper fileObjectMapper;

    /** file_blob Mapper。 */
    private final FileBlobMapper fileBlobMapper;

    /**
     * 构造 MyBatis 文件仓储。
     *
     * @param fileObjectMapper file_object Mapper
     * @param fileBlobMapper   file_blob Mapper
     */
    public MybatisFileRepository(FileObjectMapper fileObjectMapper, FileBlobMapper fileBlobMapper) {
        this.fileObjectMapper = fileObjectMapper;
        this.fileBlobMapper = fileBlobMapper;
    }

    /** 插入元数据行。 */
    @Override
    public void insertMetadata(FileMetadata metadata) {
        fileObjectMapper.insert(toEntity(metadata));
    }

    /** 按文件 ID 查询元数据行。 */
    @Override
    public Optional<FileMetadata> findById(long fileId) {
        FileObjectEntity entity = fileObjectMapper.selectById(fileId);
        return entity == null ? Optional.empty() : Optional.of(toMetadata(entity));
    }

    /** 条件迁移就绪行到已删除状态，保证并发删除只有一个赢家。 */
    @Override
    public boolean markDeleted(long fileId, long updateTime) {
        int updated = fileObjectMapper.update(null, Wrappers.<FileObjectEntity>lambdaUpdate()
                .set(FileObjectEntity::getStatus, FileMetadata.STATUS_DELETED)
                .set(FileObjectEntity::getUpdateTime, updateTime)
                .eq(FileObjectEntity::getId, fileId)
                .eq(FileObjectEntity::getStatus, FileMetadata.STATUS_READY));
        return updated == 1;
    }

    /** 物理删除元数据行。 */
    @Override
    public void deleteMetadataRow(long fileId) {
        fileObjectMapper.deleteById(fileId);
    }

    /** 写入 database 后端内容行。 */
    @Override
    public void insertBlob(long blobId, long fileId, byte[] content, long createTime) {
        FileBlobEntity entity = new FileBlobEntity();
        entity.setId(blobId);
        entity.setFileId(fileId);
        entity.setContent(content);
        entity.setCreateTime(createTime);
        entity.setUpdateTime(createTime);
        fileBlobMapper.insert(entity);
    }

    /** 读取 database 后端内容行（整载返回；单文件上限决定了内存占用可控）。 */
    @Override
    public Optional<byte[]> findBlob(long fileId) {
        FileBlobEntity entity = fileBlobMapper.selectOne(Wrappers.<FileBlobEntity>lambdaQuery()
                .eq(FileBlobEntity::getFileId, fileId));
        return entity == null ? Optional.empty() : Optional.ofNullable(entity.getContent());
    }

    /** 删除 database 后端内容行。 */
    @Override
    public void deleteBlob(long fileId) {
        fileBlobMapper.delete(Wrappers.<FileBlobEntity>lambdaQuery()
                .eq(FileBlobEntity::getFileId, fileId));
    }

    /**
     * 元数据中立模型转 Entity。
     *
     * @param metadata 中立模型
     * @return Entity
     */
    private FileObjectEntity toEntity(FileMetadata metadata) {
        FileObjectEntity entity = new FileObjectEntity();
        entity.setId(metadata.id());
        entity.setStorageKey(metadata.storageKey());
        entity.setStorageProvider(metadata.storageProvider());
        entity.setOriginalName(metadata.originalName());
        entity.setContentType(metadata.contentType());
        entity.setSizeBytes(metadata.sizeBytes());
        entity.setSha256(metadata.sha256());
        entity.setBizType(metadata.bizType());
        entity.setUploadedBy(metadata.uploadedBy());
        entity.setStatus(metadata.status());
        entity.setCreateTime(metadata.createTime());
        entity.setUpdateTime(metadata.updateTime());
        return entity;
    }

    /**
     * Entity 转元数据中立模型。
     *
     * @param entity Entity
     * @return 中立模型
     */
    private FileMetadata toMetadata(FileObjectEntity entity) {
        return new FileMetadata(
                entity.getId(),
                entity.getStorageKey(),
                entity.getStorageProvider(),
                entity.getOriginalName(),
                entity.getContentType(),
                entity.getSizeBytes(),
                entity.getSha256(),
                entity.getBizType(),
                entity.getUploadedBy(),
                entity.getStatus(),
                entity.getCreateTime(),
                entity.getUpdateTime());
    }
}
