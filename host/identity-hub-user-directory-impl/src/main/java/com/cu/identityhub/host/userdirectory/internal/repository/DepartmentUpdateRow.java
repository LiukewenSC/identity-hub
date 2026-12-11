package com.cu.identityhub.host.userdirectory.internal.repository;

/**
 * 修改部门时写入部门表的最终字段集合。
 *
 * @param name      部门名称
 * @param parentId  父部门 ID
 * @param sortOrder 排序值
 * @author kewen
 * @since 2026-12-09
 */
public record DepartmentUpdateRow(String name, long parentId, int sortOrder) {
}
