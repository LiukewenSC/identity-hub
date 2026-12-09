package com.cu.sso.user.directory.internal;

import com.cu.sso.user.directory.CreateDepartmentCommand;
import com.cu.sso.user.directory.DepartmentDetail;
import com.cu.sso.user.directory.DepartmentErrors;
import com.cu.sso.user.directory.DepartmentNode;
import com.cu.sso.user.directory.DepartmentSummary;
import com.cu.sso.user.directory.OrganizationManagement;
import com.cu.sso.user.directory.UpdateDepartmentCommand;
import com.cu.sso.user.directory.UserDirectoryException;
import com.cu.sso.user.directory.internal.mapper.UdDeptMapper;
import com.cu.sso.user.directory.internal.mapper.UdUserDeptMapper;
import com.cu.sso.user.directory.internal.repository.MybatisOrganizationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证组织机构单根树、编码不可变、移动防环和归档保护。
 *
 * @author kewen
 * @since 2026-12-08
 */
class DefaultOrganizationManagementTest {

    @TempDir
    Path tempDir;

    @Test
    void createsTreeAndArchivesLeafDepartment() throws Exception {
        Fixture fixture = fixture();
        OrganizationManagement management = fixture.management();

        DepartmentDetail rd = management.createDepartment(
                new CreateDepartmentCommand("D001", "研发部", 0L, 1));
        DepartmentDetail sub = management.createDepartment(
                new CreateDepartmentCommand("D0011", "平台组", rd.id(), 1));
        DepartmentDetail ops = management.createDepartment(
                new CreateDepartmentCommand("D002", "运维部", 0L, 2));

        List<DepartmentNode> tree = management.tree(false);
        assertThat(tree).hasSize(1);
        DepartmentNode root = tree.get(0);
        assertThat(root.id()).isZero();
        assertThat(root.children()).extracting(DepartmentNode::deptCode)
                .containsExactly("D001", "D002");
        assertThat(root.children().get(0).children()).extracting(DepartmentNode::deptCode)
                .containsExactly("D0011");

        management.archiveDepartment(sub.id());
        assertThat(management.tree(false).get(0).children().get(0).children()).isEmpty();
        assertThat(management.list(true)).extracting(DepartmentSummary::deptCode)
                .contains("D0011");
        assertThat(management.getDepartment(sub.id()).archived()).isTrue();

        assertThatThrownBy(() -> management.archiveDepartment(rd.id()))
                .isInstanceOf(UserDirectoryException.class)
                .extracting(e -> ((UserDirectoryException) e).getCode())
                .isEqualTo(DepartmentErrors.DEPARTMENT_HAS_CHILDREN.code());
        assertThat(ops.id()).isPositive();
    }

    @Test
    void rejectsDuplicateCodeNameCycleAndRootMutation() throws Exception {
        OrganizationManagement management = fixture().management();
        DepartmentDetail rd = management.createDepartment(
                new CreateDepartmentCommand("D001", "研发部", 0L, 1));
        DepartmentDetail sub = management.createDepartment(
                new CreateDepartmentCommand("D0011", "平台组", rd.id(), 1));

        assertThatThrownBy(() -> management.createDepartment(
                new CreateDepartmentCommand("D001", "另一个研发部", 0L, 2)))
                .isInstanceOf(UserDirectoryException.class)
                .extracting(e -> ((UserDirectoryException) e).getCode())
                .isEqualTo(DepartmentErrors.DEPARTMENT_ALREADY_EXISTS.code());

        assertThatThrownBy(() -> management.createDepartment(
                new CreateDepartmentCommand("D002", "研发部", 0L, 2)))
                .isInstanceOf(UserDirectoryException.class)
                .extracting(e -> ((UserDirectoryException) e).getCode())
                .isEqualTo(DepartmentErrors.DEPARTMENT_ALREADY_EXISTS.code());

        assertThatThrownBy(() -> management.updateDepartment(
                rd.id(), new UpdateDepartmentCommand(null, sub.id(), null)))
                .isInstanceOf(UserDirectoryException.class)
                .extracting(e -> ((UserDirectoryException) e).getCode())
                .isEqualTo(DepartmentErrors.DEPARTMENT_CYCLE.code());

        assertThatThrownBy(() -> management.updateDepartment(
                rd.id(), new UpdateDepartmentCommand(null, rd.id(), null)))
                .isInstanceOf(UserDirectoryException.class)
                .extracting(e -> ((UserDirectoryException) e).getCode())
                .isEqualTo(DepartmentErrors.DEPARTMENT_CYCLE.code());

        assertThatThrownBy(() -> management.archiveDepartment(0L))
                .isInstanceOf(UserDirectoryException.class)
                .extracting(e -> ((UserDirectoryException) e).getCode())
                .isEqualTo(DepartmentErrors.ROOT_DEPARTMENT_IMMUTABLE.code());
    }

    @Test
    void rejectsArchiveWhenDepartmentHasUsers() throws Exception {
        Fixture fixture = fixture();
        JdbcClient jdbcClient = fixture.jdbcClient();
        DepartmentDetail dept = fixture.management().createDepartment(
                new CreateDepartmentCommand("D001", "研发部", 0L, 1));

        jdbcClient.sql("""
                        INSERT INTO ud_user (id, employee_no, username, create_time, update_time)
                        VALUES (1, 'E0001', 'admin', 1, 1)
                        """).update();
        long userId = jdbcClient.sql("SELECT id FROM ud_user WHERE employee_no = 'E0001'")
                .query(Long.class).single();
        jdbcClient.sql("""
                        INSERT INTO ud_user_dept (id, user_id, dept_id, is_primary, create_time, update_time)
                        VALUES (1, :userId, :deptId, 1, 1, 1)
                        """).param("userId", userId).param("deptId", dept.id()).update();

        assertThatThrownBy(() -> fixture.management().archiveDepartment(dept.id()))
                .isInstanceOf(UserDirectoryException.class)
                .extracting(e -> ((UserDirectoryException) e).getCode())
                .isEqualTo(DepartmentErrors.DEPARTMENT_HAS_USERS.code());
    }

    private Fixture fixture() throws Exception {
        Path database = Files.createTempFile(tempDir, "ud-org", ".db");
        MybatisTestSupport.Context context = MybatisTestSupport.mysql(
                UdDeptMapper.class, UdUserDeptMapper.class);
        JdbcClient jdbcClient = context.jdbcClient();
        OrganizationManagement management = new DefaultOrganizationManagement(
                new MybatisOrganizationRepository(
                        context.mapper(UdDeptMapper.class),
                        context.mapper(UdUserDeptMapper.class)),
                new DataSourceTransactionManager(context.dataSource()));
        return new Fixture(jdbcClient, management);
    }

    private record Fixture(JdbcClient jdbcClient, OrganizationManagement management) {
    }
}
