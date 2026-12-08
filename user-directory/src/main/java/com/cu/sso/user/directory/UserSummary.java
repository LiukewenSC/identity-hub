package com.cu.sso.user.directory;

/**
 * 用户管理列表项：包含身份、账号状态和主部门信息。
 *
 * @author kewen
 * @since 2026-12-08
 */
public record UserSummary(
        long id,
        String employeeNo,
        String username,
        String name,
        String nickName,
        String displayName,
        String email,
        String phone,
        Integer gender,
        boolean enabled,
        boolean locked,
        boolean archived,
        Long primaryDeptId,
        String primaryDeptCode,
        String primaryDeptName,
        int partTimeDeptCount) {
}
