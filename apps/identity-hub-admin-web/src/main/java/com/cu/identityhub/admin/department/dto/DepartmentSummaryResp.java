package com.cu.identityhub.admin.department.dto;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 部门扁平列表项响应：供用户表单选择和部门列表展示，包含关联用户数、
 * 直接主部门人数和含下级主部门人数。
 *
 * @param id                      部门数字主键
 * @param deptCode                部门编码
 * @param name                    部门名称
 * @param parentId                父部门 ID，根部门为空
 * @param sortOrder               排序值
 * @param archived                是否已归档
 * @param userCount               关联用户总数
 * @param primaryUserCount        直接主部门用户数
 * @param subtreePrimaryUserCount 含下级的主部门用户数
 * @author kewen
 * @since 2026-12-10
 */
public record DepartmentSummaryResp(
        @JsonLongString long id,
        String deptCode,
        String name,
        @JsonLongString Long parentId,
        int sortOrder,
        boolean archived,
        int userCount,
        int primaryUserCount,
        int subtreePrimaryUserCount) {
}
