package com.cu.identityhub.admin.user.dto;

import com.cu.identityhub.core.json.JsonLongString;

import java.util.List;
import java.util.Map;

/**
 * 创建用户请求：身份资料、可选初始密码、完整部门集合与可选 USER 类型字典值。
 *
 * @param dicts USER 类型字典编码到字符串值映射，可选
 * @author kewen
 * @since 2026-12-08
 */
public record CreateUserReq(
        String employeeNo,
        String username,
        String name,
        String nickName,
        String email,
        String phone,
        Integer gender,
        Boolean enabled,
        String password,
        @JsonLongString Long primaryDeptId,
        @JsonLongString List<Long> partTimeDeptIds,
        Map<String, String> dicts) {
}
