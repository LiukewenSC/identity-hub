package com.cu.identityhub.host.userdirectory;

import java.util.List;
import java.util.Map;

/**
 * 创建用户命令：包含用户资料、可选初始密码、完整部门集合与可选扩展字典值。
 *
 * @param dicts 用户类型字典编码到字符串值映射；null 表示不写字典值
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
        List<Long> partTimeDeptIds,
        Map<String, String> dicts) {
}
