package com.cu.identityhub.host.application.internal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * application_access_grant 表的 MyBatis-Plus 实体。
 *
 * <p>只用于持久化映射，业务层使用 ApplicationAccessGrantBo 领域模型。
 * subject 为类型打头字符串表达式，表上不设系统引用列（角色型内嵌系统 code）。</p>
 *
 * @author kewen
 * @since 2026-12-11
 */
@TableName("application_access_grant")
public class ApplicationAccessGrantEntity {

    /** 雪花主键。 */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /** 应用实例业务标识。 */
    private String applicationPluginInstanceId;

    /** 主体表达式（类型打头字符串）。 */
    private String subject;

    /** 创建时间，毫秒。 */
    private long createTime;

    /** 更新时间，毫秒。 */
    private long updateTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getApplicationPluginInstanceId() {
        return applicationPluginInstanceId;
    }

    public void setApplicationPluginInstanceId(String applicationPluginInstanceId) {
        this.applicationPluginInstanceId = applicationPluginInstanceId;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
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
