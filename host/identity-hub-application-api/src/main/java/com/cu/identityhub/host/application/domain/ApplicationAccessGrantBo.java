package com.cu.identityhub.host.application.domain;

/**
 * 应用准入授权行：某应用的一个准入主体。
 *
 * <p>subject 为类型打头的字符串表达式（与权限域同一语法）：
 * `USER:&lt;employee_no&gt;`、`DEPT:&lt;dept_code&gt;`、`RELATIONDEPT:&lt;dept_code&gt;` 不带系统段，
 * `ROLE:&lt;system_code&gt;:&lt;role_code&gt;` 与 `DEPT_ROLE:&lt;dept_code&gt;:&lt;system_code&gt;:&lt;role_code&gt;` 内嵌系统 code。</p>
 *
 * @author kewen
 * @since 2026-12-11
 */
public class ApplicationAccessGrantBo {

    /** 雪花主键，仅内部关联使用。 */
    private Long id;

    /** 应用实例业务标识。 */
    private String applicationPluginInstanceId;

    /** 主体表达式（类型打头字符串）。 */
    private String subject;

    public ApplicationAccessGrantBo() {
    }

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
}
