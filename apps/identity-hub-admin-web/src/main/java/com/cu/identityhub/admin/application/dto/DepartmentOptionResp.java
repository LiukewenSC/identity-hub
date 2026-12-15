package com.cu.identityhub.admin.application.dto;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 选择器部门选项（最小投影）：仅含标识与展示字段，不含人数统计等管理视图字段。
 *
 * @param id       部门数字主键
 * @param deptCode 部门编码
 * @param name     部门名称
 * @author kewen
 * @since 2026-12-15
 */
public record DepartmentOptionResp(
        @JsonLongString long id,
        String deptCode,
        String name) {
}
