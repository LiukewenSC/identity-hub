package com.cu.sso.server.admin.user.dto;

import com.cu.sso.core.json.JsonLongString;

import java.util.List;

/**
 * 创建用户请求：身份资料、可选初始密码和完整部门集合。
 *
 * @author kewen
 * @since 2026-12-08
 */
public record CreateUserRequest(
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
        @JsonLongString List<Long> partTimeDeptIds) {
}
