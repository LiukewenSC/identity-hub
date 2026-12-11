package com.cu.identityhub.admin.application.dto;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 应用准入行响应：主体类型、完整表达式与展示名（解析失败时展示名回退为 code 本身）。
 *
 * @param id          准入行主键
 * @param subjectType 主体类型
 * @param subject     完整主体表达式（类型打头）
 * @param systemCode  角色型行所属权限系统 code；用户与部门型为空
 * @param displayName 展示名（用户姓名/部门名称/角色名称，组合主体为部门·角色）
 * @author kewen
 * @since 2026-12-11
 */
public record ApplicationAccessGrantResp(
        @JsonLongString Long id,
        String subjectType,
        String subject,
        String systemCode,
        String displayName) {
}
