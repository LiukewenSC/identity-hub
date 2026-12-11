package com.cu.identityhub.host.userdirectory;

/**
 * 用户管理查询条件：关键字、部门、是否含下级、是否仅主部门、
 * 账号状态和分页参数。
 *
 * @author kewen
 * @since 2026-12-08
 */
public record UserQuery(
        String keyword,
        Long deptId,
        boolean includeDescendants,
        Boolean primaryOnly,
        Boolean enabled,
        Boolean locked,
        Boolean archived,
        Integer page,
        Integer size) {
}
