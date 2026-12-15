package com.cu.identityhub.admin.application.dto;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 选择器用户选项（最小投影）：仅含标识与展示字段，不含联系方式等完整用户视图字段。
 *
 * @param id          用户数字主键
 * @param employeeNo  工号
 * @param username    登录用户名
 * @param name        姓名
 * @param displayName 显示名（姓名优先的展示值）
 * @author kewen
 * @since 2026-12-15
 */
public record UserOptionResp(
        @JsonLongString long id,
        String employeeNo,
        String username,
        String name,
        String displayName) {
}
