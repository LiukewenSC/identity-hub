package com.cu.identityhub.host.userdirectory;

import java.util.List;
import java.util.Map;

/**
 * 修改用户命令：工号不可修改，部门集合整体替换，字典映射按需全量替换。
 *
 * @param dicts 用户类型字典编码到字符串值映射；null 表示保持原值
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
        List<Long> partTimeDeptIds,
        Map<String, String> dicts) {
}
