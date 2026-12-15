package com.cu.identityhub.host.file;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 已存储文件的只读视图：只暴露业务需要的元数据，刻意不包含存储键、存储路径或任何存储凭据。
 *
 * @param id              文件数字主键（雪花），业务方以此引用文件
 * @param originalName    消毒后的原始文件名，仅用于展示与下载命名
 * @param contentType     由内容嗅探得到的内容类型，不来自调用方声明
 * @param sizeBytes       实际写入字节数
 * @param sha256          内容 sha256 十六进制摘要，用于完整性校验与 ETag
 * @param bizType         业务类型
 * @param uploadedBy      上传者数字主键，可为空
 * @param storageProvider 实际存储后端标识（database/local/s3）
 * @param createdAtMillis 创建时间，毫秒时间戳
 * @author kewen
 * @since 2026-12-15
 */
public record StoredFileView(
        @JsonLongString long id,
        String originalName,
        String contentType,
        long sizeBytes,
        String sha256,
        String bizType,
        Long uploadedBy,
        String storageProvider,
        long createdAtMillis) {
}
