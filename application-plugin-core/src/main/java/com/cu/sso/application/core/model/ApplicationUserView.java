package com.cu.sso.application.core.model;

import java.util.List;

/**
 * 应用插件生成用户声明所需的本地账号只读视图。
 * 视图提供稳定工号和部门编码，不包含口令散列、账号状态或内部数字 ID 的对外声明。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class ApplicationUserView {

    /** 用户数字主键，仅供宿主内部查找。 */
    private final long id;

    /** 对外稳定工号。 */
    private final String employeeNo;

    /** 登录用户名。 */
    private final String username;

    /** 显示名。 */
    private final String displayName;

    /** 邮箱。 */
    private final String email;

    /** 手机号。 */
    private final String phone;

    /** 主部门编码。 */
    private final String primaryDeptCode;

    /** 主部门和兼职部门的完整编码集合。 */
    private final List<String> deptCodes;

    public ApplicationUserView(long id, String employeeNo, String username, String displayName,
                               String email, String phone, String primaryDeptCode, List<String> deptCodes) {
        this.id = id;
        this.employeeNo = employeeNo;
        this.username = username;
        this.displayName = displayName;
        this.email = email;
        this.phone = phone;
        this.primaryDeptCode = primaryDeptCode;
        this.deptCodes = deptCodes == null ? List.of() : List.copyOf(deptCodes);
    }

    /** 返回用户数字主键。 */
    public long getId() {
        return id;
    }

    /** 返回对外稳定工号。 */
    public String getEmployeeNo() {
        return employeeNo;
    }

    /** 返回登录用户名。 */
    public String getUsername() {
        return username;
    }

    /** 返回显示名。 */
    public String getDisplayName() {
        return displayName;
    }

    /** 返回邮箱。 */
    public String getEmail() {
        return email;
    }

    /** 返回手机号。 */
    public String getPhone() {
        return phone;
    }

    /** 返回主部门编码。 */
    public String getPrimaryDeptCode() {
        return primaryDeptCode;
    }

    /** 返回主部门和兼职部门的完整编码集合。 */
    public List<String> getDeptCodes() {
        return deptCodes;
    }
}
