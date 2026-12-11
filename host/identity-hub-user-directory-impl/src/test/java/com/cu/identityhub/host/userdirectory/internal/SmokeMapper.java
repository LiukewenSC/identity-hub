package com.cu.identityhub.host.userdirectory.internal;

import org.apache.ibatis.annotations.Select;

/**
 * user-directory 的 MyBatis 最小冒烟 Mapper：只验证测试上下文能执行 SQL。
 *
 * @author kewen
 * @since 2026-12-09
 */
public interface SmokeMapper {

    /**
     * 返回常量 1。
     *
     * @return 常量 1
     */
    @Select("SELECT 1")
    int selectOne();
}
