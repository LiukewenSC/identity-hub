package com.cu.identityhub.plugin.application.core.model;

import java.util.List;

/**
 * 应用插件可消费的用户声明只读视图：插件仅通过此视图读取对外声明所需的账号资料，
 * 视图提供稳定工号和部门编码，不暴露口令散列、账号状态、内部 ID 表的关联键。
 *
 * @param id              用户数字主键（仅内部关联）
 * @param employeeNo      对外稳定工号
 * @param username        登录用户名
 * @param displayName     显示名
 * @param email           邮箱
 * @param phone           手机号
 * @param primaryDeptCode 主部门编码
 * @param deptCodes       部门编码和兼职部门编码集合
 * @author kewen
 * @since 2026-12-07
 */
public record ApplicationUserView(
        long id,
        String employeeNo,
        String username,
        String displayName,
        String email,
        String phone,
        String primaryDeptCode,
        List<String> deptCodes) {

    public ApplicationUserView {
        deptCodes = deptCodes == null ? List.of() : List.copyOf(deptCodes);
    }
}
