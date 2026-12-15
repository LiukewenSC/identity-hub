package com.cu.identityhub.host.file.internal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * file_object 表实体：文件 ID 到存储位置的唯一映射，只在文件持久化层使用。
 *
 * @author kewen
 * @since 2026-12-15
 */
@TableName("file_object")
public class FileObjectEntity {

    /** 文件数字主键，由服务在写入内容前雪花生成，同时用于生成存储键。 */
    @TableId(value = "id", type = IdType.INPUT)
    private Long id;

    /** 服务端生成的存储键，不含用户信息，不得进入任何响应与日志。 */
    private String storageKey;

    /** 实际存储后端配置值（database/local/s3）。 */
    private String storageProvider;

    /** 消毒后的原始文件名，仅用于展示。 */
    private String originalName;

    /** 内容嗅探得到的内容类型。 */
    private String contentType;

    /** 实际写入字节数。 */
    private long sizeBytes;

    /** 内容 sha256 十六进制摘要。 */
    private String sha256;

    /** 业务类型。 */
    private String bizType;

    /** 上传者数字主键，可为空。 */
    private Long uploadedBy;

    /** 状态：0 就绪，1 已删除（逻辑删除待物理回收）。 */
    private int status;

    /** 创建时间，epoch 毫秒。 */
    private long createTime;

    /** 更新时间，epoch 毫秒。 */
    private long updateTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public void setStorageKey(String storageKey) {
        this.storageKey = storageKey;
    }

    public String getStorageProvider() {
        return storageProvider;
    }

    public void setStorageProvider(String storageProvider) {
        this.storageProvider = storageProvider;
    }

    public String getOriginalName() {
        return originalName;
    }

    public void setOriginalName(String originalName) {
        this.originalName = originalName;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public void setSizeBytes(long sizeBytes) {
        this.sizeBytes = sizeBytes;
    }

    public String getSha256() {
        return sha256;
    }

    public void setSha256(String sha256) {
        this.sha256 = sha256;
    }

    public String getBizType() {
        return bizType;
    }

    public void setBizType(String bizType) {
        this.bizType = bizType;
    }

    public Long getUploadedBy() {
        return uploadedBy;
    }

    public void setUploadedBy(Long uploadedBy) {
        this.uploadedBy = uploadedBy;
    }

    public int getStatus() {
        return status;
    }

    public void setStatus(int status) {
        this.status = status;
    }

    public long getCreateTime() {
        return createTime;
    }

    public void setCreateTime(long createTime) {
        this.createTime = createTime;
    }

    public long getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(long updateTime) {
        this.updateTime = updateTime;
    }
}
