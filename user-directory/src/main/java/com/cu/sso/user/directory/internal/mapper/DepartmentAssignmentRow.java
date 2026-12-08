package com.cu.sso.user.directory.internal.mapper;

/**
 * 用户部门关系联表查询的原始行。
 *
 * @author kewen
 * @since 2026-12-09
 */
public class DepartmentAssignmentRow {

    private long id;
    private String deptCode;
    private String deptName;
    private boolean primaryFlag;

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getDeptCode() {
        return deptCode;
    }

    public void setDeptCode(String deptCode) {
        this.deptCode = deptCode;
    }

    public String getDeptName() {
        return deptName;
    }

    public void setDeptName(String deptName) {
        this.deptName = deptName;
    }

    public boolean isPrimaryFlag() {
        return primaryFlag;
    }

    public void setPrimaryFlag(boolean primaryFlag) {
        this.primaryFlag = primaryFlag;
    }
}
