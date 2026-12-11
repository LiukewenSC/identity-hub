package com.cu.identityhub.host.userdirectory.internal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cu.identityhub.host.userdirectory.internal.entity.UdUserDeptEntity;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * ud_user_dept 表的 Mapper：BaseMapper 提供基础 CRUD，
 * 用户部门关系联表查询保留自定义 SQL。
 *
 * @author kewen
 * @since 2026-12-09
 */
public interface UdUserDeptMapper extends BaseMapper<UdUserDeptEntity> {

    /**
     * 查询用户的全部部门关系，主部门排在最前。
     *
     * @param userId 用户数字 ID
     * @return 部门关系行
     */
    @Select("""
            SELECT d.id, d.dept_code, d.name, ud.is_primary AS primary_flag
            FROM ud_user_dept ud
            JOIN ud_dept d ON d.id = ud.dept_id
            WHERE ud.user_id = #{userId}
            ORDER BY ud.is_primary DESC, d.sort_order, d.id
            """)
    List<DepartmentAssignmentRow> findAssignments(@Param("userId") long userId);
}
