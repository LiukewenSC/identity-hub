package com.cu.identityhub.admin.user.dto;

import com.cu.identityhub.core.json.JsonLongString;

import java.util.List;
import java.util.Map;

/**
 * 用户管理详情响应：包含资料、部门关系、凭据状态、只读时间字段与 USER 类型有效字典值，不含密码材料。
 *
 * @param id                  用户数字主键
 * @param employeeNo          工号
 * @param username            登录用户名
 * @param name                姓名
 * @param nickName            昵称
 * @param displayName         显示名
 * @param email               邮箱
 * @param phone               手机号
 * @param gender              性别编码，可空
 * @param enabled             是否启用
 * @param locked              是否锁定
 * @param archived            是否归档
 * @param departments         部门关系列表
 * @param passwordConfigured  是否已配置密码
 * @param credentialEnabled   密码凭据是否启用
 * @param passwordExpiredTime 密码过期时间（毫秒），可空
 * @param accountLockedDeadline 账号锁定截止时间（毫秒），可空
 * @param createdAt           创建时间（毫秒）
 * @param updatedAt           更新时间（毫秒）
 * @param avatarFileId        头像文件 ID，可空
 * @param dicts               USER 类型有效字典值映射
 * @author kewen
 * @since 2026-12-10
 */
public record UserDetailResp(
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
        List<DepartmentAssignmentResp> departments,
        boolean passwordConfigured,
        boolean credentialEnabled,
        Long passwordExpiredTime,
        Long accountLockedDeadline,
        long createdAt,
        long updatedAt,
        @JsonLongString Long avatarFileId,
        Map<String, String> dicts) {
}
