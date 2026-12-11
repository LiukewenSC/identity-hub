package com.cu.identityhub.host.userdirectory;

import java.util.List;

/**
 * 修改用户命令：工号不可修改，部门集合整体替换。
 *
 * @author kewen
 * @since 2026-12-08
 */
public record UpdateUserCommand(
        String username,
        String name,
        String nickName,
        String email,
        String phone,
        Integer gender,
        long primaryDeptId,
        List<Long> partTimeDeptIds) {
}
