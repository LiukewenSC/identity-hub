package com.cu.identityhub.host.file.internal.repository;

import java.util.Optional;

/**
 * 文件元数据与 database 后端内容的仓储端口，出入参均为中立模型。
 *
 * @author kewen
 * @since 2026-12-15
 */
public interface FileRepository {

    /**
     * 插入一条就绪元数据行。
     *
     * @param metadata 元数据（状态须为就绪，时间由调用方填充）
     */
    void insertMetadata(FileMetadata metadata);

    /**
     * 按文件 ID 查询元数据行（包含已删除行，由调用方裁决可见性）。
     *
     * @param fileId 文件 ID
     * @return 元数据行，不存在时为空
     */
    Optional<FileMetadata> findById(long fileId);

    /**
     * 把就绪行置为已删除，使其对一切读取不可见。
     *
     * @param fileId     文件 ID
     * @param updateTime 更新时间，epoch 毫秒
     * @return 本次是否真实完成了就绪到已删除的迁移
     */
    boolean markDeleted(long fileId, long updateTime);

    /**
     * 物理删除元数据行（仅在物理内容已删除后调用）。
     *
     * @param fileId 文件 ID
     */
    void deleteMetadataRow(long fileId);

    /**
     * 为 database 后端写入内容行。
     *
     * @param blobId     内容行雪花主键
     * @param fileId     所属文件 ID
     * @param content    内容字节
     * @param createTime 创建与更新时间，epoch 毫秒
     */
    void insertBlob(long blobId, long fileId, byte[] content, long createTime);

    /**
     * 读取 database 后端的内容行。
     *
     * @param fileId 所属文件 ID
     * @return 内容字节，不存在时为空
     */
    Optional<byte[]> findBlob(long fileId);

    /**
     * 删除 database 后端的内容行。
     *
     * @param fileId 所属文件 ID
     */
    void deleteBlob(long fileId);
}
