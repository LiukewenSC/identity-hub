package com.cu.identityhub.host.userdirectory.internal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cu.identityhub.host.userdirectory.internal.entity.UdUserEntity;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * ud_user 表的 Mapper：BaseMapper 提供基础 CRUD，
 * 用户管理列表/计数和动态过滤保留自定义 SQL。
 *
 * @author kewen
 * @since 2026-12-09
 */
public interface UdUserMapper extends BaseMapper<UdUserEntity> {

    /**
     * 分页查询用户列表，包含主部门和兼职部门数量。
     *
     * @param keyword     已转义的模糊查询关键字；为空表示不过滤
     * @param deptIds     部门 ID 列表；为空表示不过滤
     * @param primaryOnly 是否只匹配主部门关系
     * @param enabled     启用状态过滤；为空表示不过滤
     * @param locked      锁定状态过滤；为空表示不过滤
     * @param archived    归档状态过滤
     * @param limit       每页条数
     * @param offset      偏移量
     * @return 用户列表行
     */
    @Select("""
            <script>
            SELECT u.*, pd.id AS primary_dept_id, pd.dept_code AS primary_dept_code,
                   pd.name AS primary_dept_name,
                   (SELECT COUNT(*) FROM ud_user_dept x
                     WHERE x.user_id = u.id AND x.is_primary = 0) AS part_time_count
            FROM ud_user u
            LEFT JOIN ud_user_dept pud ON pud.user_id = u.id AND pud.is_primary = 1
            LEFT JOIN ud_dept pd ON pd.id = pud.dept_id
            <where>
              <if test="keyword != null">
                AND (u.employee_no LIKE #{keyword} ESCAPE '!' OR u.username LIKE #{keyword} ESCAPE '!'
                     OR u.name LIKE #{keyword} ESCAPE '!' OR u.nick_name LIKE #{keyword} ESCAPE '!'
                     OR u.email LIKE #{keyword} ESCAPE '!' OR u.phone LIKE #{keyword} ESCAPE '!')
              </if>
              <if test="deptIds != null and deptIds.size() > 0">
                AND u.id IN (SELECT user_id FROM ud_user_dept
                  WHERE dept_id IN
                  <foreach collection="deptIds" item="deptId" open="(" separator="," close=")">#{deptId}</foreach>
                  <if test="primaryOnly"> AND is_primary = 1 </if>)
              </if>
              <if test="enabled != null"> AND u.enabled = #{enabled}</if>
              <if test="locked != null"> AND u.locked = #{locked}</if>
              AND u.archived = #{archived}
            </where>
            ORDER BY u.employee_no, u.id
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<UserSummaryRow> listUsers(@Param("keyword") String keyword,
                                   @Param("deptIds") List<Long> deptIds,
                                   @Param("primaryOnly") boolean primaryOnly,
                                   @Param("enabled") Integer enabled,
                                   @Param("locked") Integer locked,
                                   @Param("archived") int archived,
                                   @Param("limit") int limit,
                                   @Param("offset") long offset);

    /**
     * 统计用户列表总数，过滤条件与 {@link #listUsers} 保持一致。
     *
     * @param keyword     已转义的模糊查询关键字；为空表示不过滤
     * @param deptIds     部门 ID 列表；为空表示不过滤
     * @param primaryOnly 是否只匹配主部门关系
     * @param enabled     启用状态过滤；为空表示不过滤
     * @param locked      锁定状态过滤；为空表示不过滤
     * @param archived    归档状态过滤
     * @return 总数
     */
    @Select("""
            <script>
            SELECT COUNT(*)
            FROM ud_user u
            <where>
              <if test="keyword != null">
                AND (u.employee_no LIKE #{keyword} ESCAPE '!' OR u.username LIKE #{keyword} ESCAPE '!'
                     OR u.name LIKE #{keyword} ESCAPE '!' OR u.nick_name LIKE #{keyword} ESCAPE '!'
                     OR u.email LIKE #{keyword} ESCAPE '!' OR u.phone LIKE #{keyword} ESCAPE '!')
              </if>
              <if test="deptIds != null and deptIds.size() > 0">
                AND u.id IN (SELECT user_id FROM ud_user_dept
                  WHERE dept_id IN
                  <foreach collection="deptIds" item="deptId" open="(" separator="," close=")">#{deptId}</foreach>
                  <if test="primaryOnly"> AND is_primary = 1 </if>)
              </if>
              <if test="enabled != null"> AND u.enabled = #{enabled}</if>
              <if test="locked != null"> AND u.locked = #{locked}</if>
              AND u.archived = #{archived}
            </where>
            </script>
            """)
    long countUsers(@Param("keyword") String keyword,
                    @Param("deptIds") List<Long> deptIds,
                    @Param("primaryOnly") boolean primaryOnly,
                    @Param("enabled") Integer enabled,
                    @Param("locked") Integer locked,
                    @Param("archived") int archived);
}
