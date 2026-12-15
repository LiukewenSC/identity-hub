package com.cu.identityhub.host.file.internal.repository;

/**
 * 文件元数据的仓储中立模型：字段与 file_object 表一一对应，Entity 不得泄漏到服务层。
 *
 * @param id              文件数字主键
 * @param storageKey      服务端生成的存储键，不得进入响应与日志
 * @param storageProvider 实际存储后端配置值
 * @param originalName    消毒后的原始文件名
 * @param contentType     嗅探后的内容类型
 * @param sizeBytes       实际字节数
 * @param sha256          内容 sha256 摘要
 * @param bizType         业务类型
 * @param uploadedBy      上传者数字主键，可为空
 * @param status          状态：0 就绪，1 已删除
 * @param createTime      创建时间，epoch 毫秒
 * @param updateTime      更新时间，epoch 毫秒
 * @author kewen
 * @since 2026-12-15
 */
public record FileMetadata(
        long id,
        String storageKey,
        String storageProvider,
        String originalName,
        String contentType,
        long sizeBytes,
        String sha256,
        String bizType,
        Long uploadedBy,
        int status,
        long createTime,
        long updateTime) {

    /** 元数据状态：就绪。 */
    public static final int STATUS_READY = 0;

    /** 元数据状态：已删除（逻辑失效，物理内容待回收）。 */
    public static final int STATUS_DELETED = 1;
}
