package com.cu.identityhub.host.dictionary;

/**
 * 内置数据字典目标类型常量：字典定义按类型匹配目标对象域，类型本身是策略扩展维度。
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class DictionaryTypes {

    /** 用户类型：目标 ID 对应用户主键。 */
    public static final String USER = "USER";

    /** 部门类型：目标 ID 对应部门主键。 */
    public static final String DEPT = "DEPT";

    /** 权限系统角色类型：目标 ID 对应角色主键，定义全局适用。 */
    public static final String ROLE = "ROLE";

    private DictionaryTypes() {
    }
}
