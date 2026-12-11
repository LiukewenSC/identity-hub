package com.cu.identityhub.host.permission.internal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * authz_function_grant 表的 MyBatis-Plus 实体，只在 permission-system 内部使用。
 *
 * @author kewen
 * @since 2026-12-10
 */
@TableName("authz_function_grant")
public class AuthzFunctionGrantEntity {

    /** 雪花主键。 */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属权限系统，冗余列，写入时与功能系统校验一致。 */
    private Long systemId;

    /** 功能 ID。 */
    private Long functionId;

    /** 操作码；`*` 表示该功能下所有操作。 */
    private String operationCode;

    /** 主体表达式（类型打头），例如 `ROLE:hr:admin`。 */
    private String subject;

    /** 描述。 */
    private String description;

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

    public Long getSystemId() {
        return systemId;
    }

    public void setSystemId(Long systemId) {
        this.systemId = systemId;
    }

    public Long getFunctionId() {
        return functionId;
    }

    public void setFunctionId(Long functionId) {
        this.functionId = functionId;
    }

    public String getOperationCode() {
        return operationCode;
    }

    public void setOperationCode(String operationCode) {
        this.operationCode = operationCode;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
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
