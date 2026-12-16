package com.cu.identityhub.host.userdirectory.internal.repository;

import com.cu.identityhub.test.support.MybatisTestSupport;
import com.cu.identityhub.host.userdirectory.DepartmentIdentity;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdDeptMapper;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserDeptMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证组织机构只读目录的部门编码查询、用户部门和严格上级链语义。
 *
 * @author kewen
 * @since 2026-12-10
 */
class OrganizationDirectoryRepositoryTest {

    @Test
    void findsDepartmentsAndWalksAncestorsWithoutSelfOrRoot() {
        MybatisTestSupport.Context context = MybatisTestSupport.mysql(UdDeptMapper.class, UdUserDeptMapper.class);
        insertDept(context, 81001, "A", 0, false);
        insertDept(context, 81002, "B", 81001, false);
        insertDept(context, 81003, "C", 81002, false);
        insertDept(context, 81004, "ARCH", 0, true);
        insertDept(context, 81005, "D", 81004, false);
        insertDept(context, 81006, "E", 81005, false);

        OrganizationRepository repository = new MybatisOrganizationRepository(
                context.mapper(UdDeptMapper.class), context.mapper(UdUserDeptMapper.class));

        assertThat(repository.findIdentityByCode("A"))
                .map(DepartmentIdentity::id)
                .contains(81001L);
        assertThat(repository.findIdentityByCode("ARCH")).isEmpty();

        assertThat(repository.listAncestors(81003))
                .extracting(DepartmentIdentity::deptCode)
                .containsExactly("A", "B");
        assertThat(repository.listAncestors(81001)).isEmpty();
        assertThat(repository.listAncestors(99999)).isEmpty();
        assertThat(repository.listAncestors(81006))
                .extracting(DepartmentIdentity::deptCode)
                .containsExactly("D");

        context.jdbcClient().sql("""
                        INSERT INTO ud_user_dept (id, user_id, dept_id, is_primary, create_time, update_time)
                        VALUES (82001, 10001, 81001, 0, 1, 1),
                               (82002, 10001, 81003, 0, 1, 1),
                               (82003, 10001, 81004, 0, 1, 1)
                        """)
                .update();

        // 种子管理员 10001 直接挂在根部门；根部门是真实行且未归档，因此会出现在用户部门里。
        assertThat(repository.listUserDepartments(10001))
                .extracting(DepartmentIdentity::deptCode)
                .containsExactly("A", "C", "ROOT");
    }

    @Test
    void walksAncestorsEquivalentlyThroughDeepCycleSelfAndMissingParent() {
        MybatisTestSupport.Context context = MybatisTestSupport.mysql(UdDeptMapper.class, UdUserDeptMapper.class);
        insertDept(context, 81001, "A", 0, false);
        insertDept(context, 81002, "B", 81001, false);
        insertDept(context, 81003, "C", 81002, false);
        insertDept(context, 81007, "F", 81003, false);
        insertDept(context, 81010, "X", 81011, false);
        insertDept(context, 81011, "Y", 81010, false);
        insertDept(context, 81012, "Z", 81012, false);
        insertDept(context, 81013, "W", 99998, false);

        OrganizationRepository repository = new MybatisOrganizationRepository(
                context.mapper(UdDeptMapper.class), context.mapper(UdUserDeptMapper.class));

        // 深链仍是根在前、直接上级在后，与逐行走法同一顺序契约。
        assertThat(repository.listAncestors(81007))
                .extracting(DepartmentIdentity::deptCode)
                .containsExactly("A", "B", "C");
        // 成环只取环内未访问到的上级一次便停（X 的上级 Y，Y 的父已访问不再展开）。
        assertThat(repository.listAncestors(81010))
                .extracting(DepartmentIdentity::deptCode)
                .containsExactly("Y");
        // 自引用父行不进结果；缺失父行到此为止；不存在的部门为空。
        assertThat(repository.listAncestors(81012)).isEmpty();
        assertThat(repository.listAncestors(81013)).isEmpty();
        assertThat(repository.listAncestors(99999)).isEmpty();
    }

    private void insertDept(MybatisTestSupport.Context context, long id, String code,
                            long parentId, boolean archived) {
        context.jdbcClient().sql("""
                        INSERT INTO ud_dept
                          (id, dept_code, name, parent_id, sort_order, archived, create_time, update_time)
                        VALUES (:id, :code, :name, :parentId, 0, :archived, 1, 1)
                        """)
                .param("id", id)
                .param("code", code)
                .param("name", code)
                .param("parentId", parentId)
                .param("archived", archived)
                .update();
    }
}
