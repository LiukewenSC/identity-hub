package com.cu.identityhub.host.file;

import java.io.InputStream;

/**
 * 文件写入命令：携带内容流与业务归属信息，具体格式与上限由业务类型策略裁决。
 *
 * @param content          文件内容流，由文件服务读尽，本方法不关闭该流
 * @param originalName     调用方提交的原始文件名，仅用于展示，落库前会被消毒，永不作为存储路径
 * @param bizType          业务类型，须命中已配置的策略，如 {@code user-avatar}
 * @param uploadedBy       上传者数字主键，可为空（系统内部写入时为空）
 * @param declaredSizeBytes 调用方声明的文件大小，仅作提示，裁决以实际流统计为准，可为空
 * @author kewen
 * @since 2026-12-15
 */
public record StoreFileCommand(
        InputStream content,
        String originalName,
        String bizType,
        Long uploadedBy,
        Long declaredSizeBytes) {
}
