package com.cu.identityhub.host.file;

import com.cu.identityhub.core.exception.ErrorDefinition;

/**
 * 文件存储的稳定错误定义。错误消息只承载稳定 code 与安全文案，不包含文件内容、存储键或存储凭据。
 *
 * @author kewen
 * @since 2026-12-15
 */
public final class FileErrors {

    /** 文件不存在或已删除。 */
    public static final ErrorDefinition FILE_NOT_FOUND =
            new ErrorDefinition("FILE_NOT_FOUND", "File not found");

    /** 文件超过业务类型策略的大小上限。 */
    public static final ErrorDefinition FILE_TOO_LARGE =
            new ErrorDefinition("FILE_TOO_LARGE", "File exceeds the size limit");

    /** 文件内容类型不在业务类型策略允许集合内。 */
    public static final ErrorDefinition CONTENT_TYPE_NOT_ALLOWED =
            new ErrorDefinition("CONTENT_TYPE_NOT_ALLOWED", "File content type is not allowed");

    /** 业务类型未配置存储策略。 */
    public static final ErrorDefinition BIZ_TYPE_NOT_CONFIGURED =
            new ErrorDefinition("BIZ_TYPE_NOT_CONFIGURED", "File business type is not configured");

    /** 存储后端读写失败。 */
    public static final ErrorDefinition STORAGE_FAILURE =
            new ErrorDefinition("STORAGE_FAILURE", "File storage operation failed");

    /** 存储后端配置缺失或非法。 */
    public static final ErrorDefinition STORAGE_NOT_CONFIGURED =
            new ErrorDefinition("STORAGE_NOT_CONFIGURED", "File storage is not configured");

    private FileErrors() {
    }
}
