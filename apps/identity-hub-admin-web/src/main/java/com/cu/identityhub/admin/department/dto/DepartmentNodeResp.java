package com.cu.identityhub.admin.department.dto;

import com.cu.identityhub.core.json.JsonLongString;

import java.util.List;

/**
 * 部门树节点响应：children 为直接子部门，按排序值和 ID 稳定排序。
 *
 * @param id                      部门数字主键
 * @param deptCode                部门编码
 * @param name                    部门名称
 * @param parentId                父部门 ID，根部门为空
 * @param sortOrder               排序值
 * @param archived                是否已归档
 * @param userCount               全部关联用户数
 * @param primaryUserCount        直接主部门用户数
 * @param subtreePrimaryUserCount 含全部未归档后代的主部门用户数
 * @param children                直接子部门节点
 * @author kewen
 * @since 2026-12-10
 */
public record DepartmentNodeResp(
        @JsonLongString long id,
        String deptCode,
        String name,
        @JsonLongString Long parentId,
        int sortOrder,
        boolean archived,
        int userCount,
        int primaryUserCount,
        int subtreePrimaryUserCount,
        List<DepartmentNodeResp> children) {
}
