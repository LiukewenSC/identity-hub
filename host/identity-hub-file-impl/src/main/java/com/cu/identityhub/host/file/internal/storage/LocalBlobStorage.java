package com.cu.identityhub.host.file.internal.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

/**
 * local 后端：内容存入操作系统文件目录的层级路径中，仅单实例开发使用。
 *
 * <p>存储键由服务端生成，但仍做归一化 + 根目录前缀校验的纵深防御，
 * 保证任何被篡改的存储键都无法逃出根目录。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
public class LocalBlobStorage implements BlobStorage {

    /** 文件根目录（绝对路径，已归一化）。 */
    private final Path basePath;

    /**
     * 构造 local 适配器。
     *
     * @param basePath 文件根目录
     */
    public LocalBlobStorage(Path basePath) {
        this.basePath = basePath.toAbsolutePath().normalize();
    }

    /** 写入：先落同目录临时文件再原子重命名，避免读到半写文件。 */
    @Override
    public void put(long fileId, String storageKey, Path contentFile, String contentType) throws IOException {
        Path target = resolve(storageKey);
        Path parent = target.getParent();
        Files.createDirectories(parent);
        Path temp = parent.resolve(".tmp-" + fileId);
        try {
            Files.copy(contentFile, temp, StandardCopyOption.REPLACE_EXISTING);
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            // 拷贝或移动失败时不残留 .tmp 文件；移动成功后源已不存在，删除为空操作。
            try {
                Files.deleteIfExists(temp);
            } catch (IOException ignored) {
                // 残留 .tmp 由运维清扫，不掩盖主流程的失败原因。
            }
        }
    }

    /** 打开本地文件读流。 */
    @Override
    public InputStream open(long fileId, String storageKey) throws IOException {
        return Files.newInputStream(resolve(storageKey), StandardOpenOption.READ);
    }

    /** 删除本地文件，不存在视为已清理。 */
    @Override
    public void delete(long fileId, String storageKey) throws IOException {
        Files.deleteIfExists(resolve(storageKey));
    }

    /**
     * 把存储键解析为根目录内的路径，逃逸时拒绝。
     *
     * @param storageKey 服务端存储键
     * @return 根目录内的绝对路径
     * @throws IOException 存储键逃逸出根目录时抛出（消息不回显存储键）
     */
    private Path resolve(String storageKey) throws IOException {
        Path target = basePath.resolve(storageKey).normalize();
        if (!target.startsWith(basePath)) {
            throw new IOException("invalid storage path");
        }
        return target;
    }
}
