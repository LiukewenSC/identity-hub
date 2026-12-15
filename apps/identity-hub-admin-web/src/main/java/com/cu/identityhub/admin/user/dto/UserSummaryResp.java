package com.cu.identityhub.admin.user.dto;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 用户管理列表项响应：包含身份、账号状态和主部门信息。
 *
 * @param id               用户数字主键
 * @param employeeNo       工号
 * @param username         登录用户名
 * @param name             姓名
 * @param nickName         昵称
 * @param displayName      显示名
 * @param email            邮箱
 * @param phone            手机号
 * @param gender           性别编码，可空
 * @param enabled          是否启用
 * @param locked           是否锁定
 * @param archived         是否归档
 * @param primaryDeptId    主部门 ID
 * @param primaryDeptCode  主部门编码
 * @param primaryDeptName  主部门名称
 * @param partTimeDeptCount 兼职部门数量
 * @param avatarFileId      头像文件 ID，可空
 * @author kewen
 * @since 2026-12-10
 */
public record UserSummaryResp(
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
        @JsonLongString Long primaryDeptId,
        String primaryDeptCode,
        String primaryDeptName,
        int partTimeDeptCount,
        @JsonLongString Long avatarFileId) {
}
