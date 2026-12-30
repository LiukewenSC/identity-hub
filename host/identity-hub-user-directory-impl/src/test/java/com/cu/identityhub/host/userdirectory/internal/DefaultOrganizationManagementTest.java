package com.cu.identityhub.host.userdirectory.internal;

import com.cu.identityhub.host.userdirectory.CreateDepartmentCommand;
import com.cu.identityhub.host.userdirectory.DepartmentDetail;
import com.cu.identityhub.host.userdirectory.DepartmentErrors;
import com.cu.identityhub.host.userdirectory.DepartmentNode;
import com.cu.identityhub.host.userdirectory.DepartmentSummary;
import com.cu.identityhub.host.userdirectory.OrganizationManagement;
import com.cu.identityhub.host.userdirectory.UpdateDepartmentCommand;
import com.cu.identityhub.host.userdirectory.UserDirectoryException;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdDeptMapper;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserDeptMapper;
import com.cu.identityhub.host.userdirectory.internal.repository.MybatisOrganizationRepository;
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
                new CreateDepartmentCommand("D001", "研发部", 0L, 1, null));
        DepartmentDetail sub = management.createDepartment(
                new CreateDepartmentCommand("D0011", "平台组", rd.id(), 1, null));
        DepartmentDetail ops = management.createDepartment(
                new CreateDepartmentCommand("D002", "运维部", 0L, 2, null));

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
                new CreateDepartmentCommand("D001", "研发部", 0L, 1, null));
        DepartmentDetail sub = management.createDepartment(
                new CreateDepartmentCommand("D0011", "平台组", rd.id(), 1, null));

        assertThatThrownBy(() -> management.createDepartment(
                new CreateDepartmentCommand("D001", "另一个研发部", 0L, 2, null)))
                .isInstanceOf(UserDirectoryException.class)
                .extracting(e -> ((UserDirectoryException) e).getCode())
                .isEqualTo(DepartmentErrors.DEPARTMENT_ALREADY_EXISTS.code());

        assertThatThrownBy(() -> management.createDepartment(
                new CreateDepartmentCommand("D002", "研发部", 0L, 2, null)))
                .isInstanceOf(UserDirectoryException.class)
                .extracting(e -> ((UserDirectoryException) e).getCode())
                .isEqualTo(DepartmentErrors.DEPARTMENT_ALREADY_EXISTS.code());

        assertThatThrownBy(() -> management.updateDepartment(
                rd.id(), new UpdateDepartmentCommand(null, sub.id(), null, null)))
                .isInstanceOf(UserDirectoryException.class)
                .extracting(e -> ((UserDirectoryException) e).getCode())
                .isEqualTo(DepartmentErrors.DEPARTMENT_CYCLE.code());

        assertThatThrownBy(() -> management.updateDepartment(
                rd.id(), new UpdateDepartmentCommand(null, rd.id(), null, null)))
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
                new CreateDepartmentCommand("D001", "研发部", 0L, 1, null));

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

    @Test
    void countsPrimaryUsersBySubtreeAndKeepsAssociationCounts() throws Exception {
        Fixture fixture = fixture();
        OrganizationManagement management = fixture.management();
        JdbcClient jdbcClient = fixture.jdbcClient();
        DepartmentDetail rd = management.createDepartment(
                new CreateDepartmentCommand("D001", "研发部", 0L, 1, null));
        DepartmentDetail sub = management.createDepartment(
                new CreateDepartmentCommand("D0011", "平台组", rd.id(), 1, null));
        DepartmentDetail ops = management.createDepartment(
                new CreateDepartmentCommand("D002", "运维部", 0L, 2, null));

        insertUser(jdbcClient, 1, "E0001", false);
        insertUser(jdbcClient, 2, "E0002", true);
        insertUser(jdbcClient, 3, "E0003", false);
        insertAssignment(jdbcClient, 1, 1, rd.id(), true);
        insertAssignment(jdbcClient, 2, 1, ops.id(), false);
        insertAssignment(jdbcClient, 3, 2, rd.id(), true);
        insertAssignment(jdbcClient, 4, 3, sub.id(), true);

        DepartmentNode root = management.tree(false).get(0);
        DepartmentNode rdNode = root.children().get(0);
        DepartmentNode subNode = rdNode.children().get(0);
        DepartmentNode opsNode = root.children().get(1);

        assertThat(root.userCount()).isZero();
        assertThat(root.primaryUserCount()).isZero();
        assertThat(root.subtreePrimaryUserCount()).isEqualTo(2);

        assertThat(rdNode.userCount()).isEqualTo(2);
        assertThat(rdNode.primaryUserCount()).isEqualTo(1);
        assertThat(rdNode.subtreePrimaryUserCount()).isEqualTo(2);

        assertThat(subNode.userCount()).isEqualTo(1);
        assertThat(subNode.primaryUserCount()).isEqualTo(1);
        assertThat(subNode.subtreePrimaryUserCount()).isEqualTo(1);

        assertThat(opsNode.userCount()).isEqualTo(1);
        assertThat(opsNode.primaryUserCount()).isZero();
        assertThat(opsNode.subtreePrimaryUserCount()).isZero();

        DepartmentSummary summary = management.list(false).stream()
                .filter(dept -> dept.id() == rd.id())
                .findFirst()
                .orElseThrow();
        assertThat(summary.primaryUserCount()).isEqualTo(1);
        assertThat(summary.subtreePrimaryUserCount()).isEqualTo(2);

        DepartmentDetail detail = management.getDepartment(rd.id());
        assertThat(detail.primaryUserCount()).isEqualTo(1);
        assertThat(detail.subtreePrimaryUserCount()).isEqualTo(2);
    }

    private void insertUser(JdbcClient jdbcClient, long id, String employeeNo, boolean archived) {
        jdbcClient.sql("""
                        INSERT INTO ud_user
                          (id, employee_no, username, archived, create_time, update_time)
                        VALUES (:id, :employeeNo, :username, :archived, 1, 1)
                        """)
                .param("id", id)
                .param("employeeNo", employeeNo)
                .param("username", employeeNo.toLowerCase())
                .param("archived", archived ? 1 : 0)
                .update();
    }

    private void insertAssignment(JdbcClient jdbcClient, long id, long userId, long deptId, boolean primary) {
        jdbcClient.sql("""
                        INSERT INTO ud_user_dept
                          (id, user_id, dept_id, is_primary, create_time, update_time)
                        VALUES (:id, :userId, :deptId, :primary, 1, 1)
                        """)
                .param("id", id)
                .param("userId", userId)
                .param("deptId", deptId)
                .param("primary", primary ? 1 : 0)
                .update();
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
                new DataSourceTransactionManager(context.dataSource()), com.cu.identityhub.test.support.NoopDictionaryValueService.INSTANCE);
        return new Fixture(jdbcClient, management);
    }

    private record Fixture(JdbcClient jdbcClient, OrganizationManagement management) {
    }
}
