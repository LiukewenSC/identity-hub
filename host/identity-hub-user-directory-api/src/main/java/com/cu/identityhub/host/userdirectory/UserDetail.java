package com.cu.identityhub.host.userdirectory;

import com.cu.identityhub.core.json.JsonLongString;

import java.util.List;
import java.util.Map;

/**
 * 用户管理详情：包含资料、部门关系、凭据状态、只读时间字段与 USER 类型有效字典值。
 *
 * @param dicts USER 类型有效字典值映射（已保存值或默认值）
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
        @JsonLongString Long avatarFileId,
        Map<String, String> dicts) {
}
