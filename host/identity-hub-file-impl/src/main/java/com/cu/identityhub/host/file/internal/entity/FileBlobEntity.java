package com.cu.identityhub.host.file.internal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * file_blob 表实体：database 后端的物理内容行，与元数据行同生命周期，不设外键。
 *
 * @author kewen
 * @since 2026-12-15
 */
@TableName("file_blob")
public class FileBlobEntity {

    /** 内容行数字主键，雪花生成。 */
    @TableId(value = "id", type = IdType.INPUT)
    private Long id;

    /** 所属文件 ID，指向 file_object.id（引用完整性由服务层保证）。 */
    private Long fileId;

    /** 文件内容字节，仅 database 后端写入。 */
    private byte[] content;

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

    public Long getFileId() {
        return fileId;
    }

    public void setFileId(Long fileId) {
        this.fileId = fileId;
    }

    public byte[] getContent() {
        return content;
    }

    public void setContent(byte[] content) {
        this.content = content;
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
