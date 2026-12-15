package com.cu.identityhub.host.file.internal.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;

/**
 * 单个存储后端的物理读写端口：只在 file-impl 内部使用，不进入对外契约。
 *
 * <p>实现差异只存在于「内容最终放在哪」，写入输入统一为已落盘的临时文件；
 * database 后端以文件 ID 为键，其余后端以存储键为键。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
public interface BlobStorage {

    /**
     * 写入已落盘临时文件的内容。
     *
     * @param fileId      文件 ID
     * @param storageKey  服务端存储键
     * @param contentFile 已落盘的内容临时文件
     * @param contentType 嗅探后的内容类型
     * @throws IOException 写入失败时抛出，消息不得包含存储键与凭据
     */
    void put(long fileId, String storageKey, Path contentFile, String contentType) throws IOException;

    /**
     * 打开已存内容流。
     *
     * @param fileId     文件 ID
     * @param storageKey 服务端存储键
     * @return 内容流，调用方负责关闭
     * @throws IOException 读取失败时抛出
     */
    InputStream open(long fileId, String storageKey) throws IOException;

    /**
     * 删除物理内容；内容已不存在时视为成功（幂等清理）。
     *
     * @param fileId     文件 ID
     * @param storageKey 服务端存储键
     * @throws IOException 删除失败时抛出
     */
    void delete(long fileId, String storageKey) throws IOException;
}
