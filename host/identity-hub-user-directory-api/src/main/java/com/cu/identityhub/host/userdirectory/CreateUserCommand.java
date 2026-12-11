package com.cu.identityhub.host.userdirectory;

import java.util.List;

/**
 * 创建用户命令：包含用户资料、可选初始密码和完整部门集合。
 *
 * @author kewen
 * @since 2026-12-08
 */
public record CreateUserCommand(
        String employeeNo,
        String username,
        String name,
        String nickName,
        String email,
        String phone,
        Integer gender,
        Boolean enabled,
        String password,
        long primaryDeptId,
        List<Long> partTimeDeptIds) {
}
