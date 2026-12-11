package com.cu.identityhub.host.userdirectory.internal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cu.identityhub.host.userdirectory.internal.entity.UdDeptEntity;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * ud_dept 表的 Mapper：BaseMapper 提供基础 CRUD，
 * 树/列表查询和后代递归查询保留自定义 SQL。
 *
 * @author kewen
 * @since 2026-12-09
 */
public interface UdDeptMapper extends BaseMapper<UdDeptEntity> {

    /**
     * 查询部门树/列表原始行，包含关联用户数和直接主部门人数。
     *
     * @param includeArchived 是否包含已归档部门
     * @return 部门行
     */
    @Select("""
            <script>
            SELECT d.id, d.dept_code, d.name, d.parent_id, d.sort_order, d.archived,
                   d.create_time AS created_at, d.update_time AS updated_at,
                   (SELECT COUNT(*) FROM ud_user_dept ud WHERE ud.dept_id = d.id) AS user_count,
                   (SELECT COUNT(*) FROM ud_user_dept ud
                      JOIN ud_user u ON u.id = ud.user_id
                     WHERE ud.dept_id = d.id AND ud.is_primary = 1 AND u.archived = 0) AS primary_user_count
            FROM ud_dept d
            <if test="!includeArchived">WHERE d.archived = 0</if>
            ORDER BY d.parent_id, d.sort_order, d.id
            </script>
            """)
    List<DeptRow> listDeptRows(@Param("includeArchived") boolean includeArchived);

    /**
     * 按 ID 查询部门行，包含关联用户数和直接主部门人数。
     *
     * @param id 部门 ID
     * @return 部门行；不存在时为 null
     */
    @Select("""
            SELECT d.id, d.dept_code, d.name, d.parent_id, d.sort_order, d.archived,
                   d.create_time AS created_at, d.update_time AS updated_at,
                   (SELECT COUNT(*) FROM ud_user_dept ud WHERE ud.dept_id = d.id) AS user_count,
                   (SELECT COUNT(*) FROM ud_user_dept ud
                      JOIN ud_user u ON u.id = ud.user_id
                     WHERE ud.dept_id = d.id AND ud.is_primary = 1 AND u.archived = 0) AS primary_user_count
            FROM ud_dept d
            WHERE d.id = #{id}
            """)
    DeptRow findDeptRow(@Param("id") long id);

    /**
     * 统计部门及全部未归档后代的主部门用户数。
     *
     * @param id 部门 ID
     * @return 主部门用户数；归档部门或不存在时为 0
     */
    @Select("""
            WITH RECURSIVE dept_tree(id) AS (
              SELECT id FROM ud_dept WHERE id = #{id} AND archived = 0
              UNION
              SELECT d.id FROM ud_dept d
              JOIN dept_tree t ON d.parent_id = t.id
              WHERE d.archived = 0
            )
            SELECT COUNT(DISTINCT ud.user_id)
            FROM ud_user_dept ud
            JOIN ud_user u ON u.id = ud.user_id
            JOIN dept_tree t ON t.id = ud.dept_id
            WHERE ud.is_primary = 1 AND u.archived = 0
            """)
    long countSubtreePrimaryUsers(@Param("id") long id);

    /**
     * 查询部门及其所有未归档后代 ID。
     *
     * @param deptId 起始部门 ID
     * @return 部门 ID 列表
     */
    @Select("""
            WITH RECURSIVE dept_tree(id) AS (
              SELECT id FROM ud_dept WHERE id = #{deptId} AND archived = 0
              UNION
              SELECT d.id FROM ud_dept d
              JOIN dept_tree t ON d.parent_id = t.id
              WHERE d.archived = 0
            )
            SELECT id FROM dept_tree
            """)
    List<Long> findDeptIdsWithDescendants(@Param("deptId") long deptId);
}
