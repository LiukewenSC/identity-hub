package com.cu.identityhub.admin.department.dto;

import com.cu.identityhub.core.json.JsonLongString;

import java.util.Map;

/**
 * 部门详情响应：包含编码、父部门、排序、归档状态、关联用户数、
 * 直接主部门人数、含下级主部门人数与 DEPT 类型有效字典值。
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
 * @param createdAt               创建时间（毫秒）
 * @param updatedAt               更新时间（毫秒）
 * @param dicts                   DEPT 类型有效字典值映射
 * @author kewen
 * @since 2026-12-10
 */
public record DepartmentDetailResp(
        @JsonLongString long id,
        String deptCode,
        String name,
        @JsonLongString Long parentId,
        int sortOrder,
        boolean archived,
        int userCount,
        int primaryUserCount,
        int subtreePrimaryUserCount,
        long createdAt,
        long updatedAt,
        Map<String, String> dicts) {
}
