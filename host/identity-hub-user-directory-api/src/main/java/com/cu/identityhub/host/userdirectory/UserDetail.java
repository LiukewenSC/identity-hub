package com.cu.identityhub.host.userdirectory;

import com.cu.identityhub.core.json.JsonLongString;

import java.util.List;

/**
 * 用户管理详情：包含资料、部门关系、凭据状态和只读时间字段。
 *
 * @author kewen
 * @since 2026-12-08
 */
public record UserDetail(
        @JsonLongString long id,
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
        List<DepartmentAssignment> departments,
        boolean passwordConfigured,
        boolean credentialEnabled,
        Long passwordExpiredTime,
        Long accountLockedDeadline,
        long createdAt,
        long updatedAt,
        @JsonLongString Long avatarFileId) {
}
