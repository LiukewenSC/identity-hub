package com.cu.identityhub.host.userdirectory.internal.repository;

import java.util.List;

/**
 * 用户列表查询条件：由服务层规范化后传入仓储，避免多参数 Map。
 *
 * @param keywordPattern 已包裹通配符的搜索关键字；为空表示不过滤
 * @param deptIds        部门 ID 列表；为空表示不过滤
 * @param primaryOnly    是否只匹配主部门关系
 * @param enabled        启用状态；为空表示不过滤
 * @param locked         锁定状态；为空表示不过滤
 * @param archived       归档状态
 * @author kewen
 * @since 2026-12-09
 */
public record UserListQuery(
        String keywordPattern,
        List<Long> deptIds,
        boolean primaryOnly,
        Integer enabled,
        Integer locked,
        int archived) {
}
