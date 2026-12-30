package com.cu.identityhub.host.userdirectory.internal;

import com.cu.identityhub.host.dictionary.DictionaryTypes;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.userdirectory.CreateDepartmentCommand;
import com.cu.identityhub.host.userdirectory.CreateUserCommand;
import com.cu.identityhub.host.userdirectory.DepartmentDetail;
import com.cu.identityhub.host.userdirectory.DepartmentErrors;
import com.cu.identityhub.host.userdirectory.OrganizationManagement;
import com.cu.identityhub.host.userdirectory.PasswordCredentialManager;
import com.cu.identityhub.host.userdirectory.UpdateDepartmentCommand;
import com.cu.identityhub.host.userdirectory.UpdateUserCommand;
import com.cu.identityhub.host.userdirectory.UserDetail;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserDirectoryException;
import com.cu.identityhub.host.userdirectory.UserManagement;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdDeptMapper;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdSettingMapper;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserCredentialMapper;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserDeptMapper;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserMapper;
import com.cu.identityhub.host.userdirectory.internal.repository.MybatisOrganizationRepository;
import com.cu.identityhub.host.userdirectory.internal.repository.MybatisPasswordCredentialRepository;
import com.cu.identityhub.host.userdirectory.internal.repository.MybatisUdSettingRepository;
import com.cu.identityhub.host.userdirectory.internal.repository.MybatisUdUserRepository;
import com.cu.identityhub.host.userdirectory.internal.repository.MybatisUserManagementRepository;
import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.test.support.InMemoryDictionaryValueService;
import com.cu.identityhub.test.support.MybatisTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/**
 * 验证用户与部门域接入数据字典值时的同事务写入、回滚、详情装配与归档保留。
 *
 * @author kewen
 * @since 2026-12-30
 */
class DomainDictionaryIntegrationTest {

    private static final SnowflakeIdGenerator ID_GENERATOR = new SnowflakeIdGenerator(1, 1);

    private InMemoryDictionaryValueService dictionary;
    private UserManagement userManagement;
    private OrganizationManagement organizationManagement;
    private UserDirectory userDirectory;
    private JdbcClient jdbcClient;

    @BeforeEach
    void setUp() {
        MybatisTestSupport.Context context = MybatisTestSupport.mysql(
                UdUserMapper.class, UdUserCredentialMapper.class,
                UdDeptMapper.class, UdUserDeptMapper.class, UdSettingMapper.class);
        jdbcClient = context.jdbcClient();
        DataSourceTransactionManager transactionManager = new DataSourceTransactionManager(context.dataSource());
        PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        UdUserMapper userMapper = context.mapper(UdUserMapper.class);
        UdUserCredentialMapper credentialMapper = context.mapper(UdUserCredentialMapper.class);
        UdDeptMapper deptMapper = context.mapper(UdDeptMapper.class);
        UdUserDeptMapper userDeptMapper = context.mapper(UdUserDeptMapper.class);
        MybatisUdUserRepository userRepository = new MybatisUdUserRepository(userMapper);
        MybatisPasswordCredentialRepository credentialRepository =
                new MybatisPasswordCredentialRepository(credentialMapper, userMapper, ID_GENERATOR);
        MybatisUserManagementRepository userManagementRepository =
                new MybatisUserManagementRepository(userMapper, credentialMapper, userDeptMapper);
        MybatisOrganizationRepository organizationRepository =
                new MybatisOrganizationRepository(deptMapper, userDeptMapper);
        PasswordCredentialManager credentialManager = new DefaultPasswordCredentialManager(
                credentialRepository, encoder,
                new DefaultUserPolicyService(
                        new MybatisUdSettingRepository(context.mapper(UdSettingMapper.class),
                                entity -> ID_GENERATOR.nextId()),
                        transactionManager));
        dictionary = new InMemoryDictionaryValueService();
        userManagement = new DefaultUserManagement(
                userManagementRepository, organizationRepository, credentialManager,
                transactionManager, mock(FileStorageService.class), dictionary);
        organizationManagement = new DefaultOrganizationManagement(
                organizationRepository, transactionManager, dictionary);
        userDirectory = new DefaultUserDirectory(userRepository);
    }

    @Test
    void departmentDictionaryLifecycleAndRollback() {
        DepartmentDetail created = organizationManagement.createDepartment(
                new CreateDepartmentCommand("D101", "研发部", 0L, 1, Map.of("cost_center", "CC01")));
        assertThat(created.dicts()).containsEntry("cost_center", "CC01");
        assertThat(dictionary.replaceCount()).isEqualTo(1);
        assertThat(dictionary.updateReplaceCount()).isZero();
        assertThat(dictionary.storedValues(DictionaryTypes.DEPT, created.id()))
                .containsEntry("cost_center", "CC01");
        assertThat(organizationManagement.getDepartment(created.id()).dicts())
                .containsEntry("cost_center", "CC01");
        assertThat(organizationManagement.tree(false).get(0).children())
                .extracting(node -> node.deptCode()).contains("D101");

        organizationManagement.updateDepartment(created.id(),
                new UpdateDepartmentCommand("研发中心", null, null, null));
        assertThat(dictionary.storedValues(DictionaryTypes.DEPT, created.id()))
                .containsEntry("cost_center", "CC01");

        DepartmentDetail replaced = organizationManagement.updateDepartment(created.id(),
                new UpdateDepartmentCommand("研发中心", null, null, Map.of("cost_center", "CC02")));
        assertThat(replaced.dicts()).containsEntry("cost_center", "CC02");
        assertThat(dictionary.updateReplaceCount()).isEqualTo(2);

        DepartmentDetail archived = organizationManagement.archiveDepartment(created.id());
        assertThat(archived.archived()).isTrue();
        assertThat(archived.dicts()).containsEntry("cost_center", "CC02");

        DepartmentDetail parent = organizationManagement.createDepartment(
                new CreateDepartmentCommand("D102", "父部门", 0L, 2, Map.of("cost_center", "P")));
        organizationManagement.createDepartment(
                new CreateDepartmentCommand("D103", "子部门", parent.id(), 1, null));
        assertThatThrownBy(() -> organizationManagement.archiveDepartment(parent.id()))
                .isInstanceOf(UserDirectoryException.class)
                .satisfies(error -> assertThat(((UserDirectoryException) error).getCode())
                        .isEqualTo(DepartmentErrors.DEPARTMENT_HAS_CHILDREN.code()));
        assertThat(dictionary.storedValues(DictionaryTypes.DEPT, parent.id()))
                .containsEntry("cost_center", "P");

        dictionary.failNextReplace(new IllegalStateException("dict failure"));
        assertThatThrownBy(() -> organizationManagement.createDepartment(
                new CreateDepartmentCommand("D104", "失败部门", 0L, 3, Map.of("cost_center", "X"))))
                .isInstanceOf(IllegalStateException.class);
        assertThat(count("ud_dept", "dept_code", "D104")).isZero();
        assertThat(dictionary.storedValues(DictionaryTypes.DEPT, 99999L)).isEmpty();
    }

    @Test
    void userDictionaryLifecycleRollbackAndArchivePreserve() {
        DepartmentDetail dept = organizationManagement.createDepartment(
                new CreateDepartmentCommand("D201", "平台部", 0L, 1, null));
        UserDetail user = userManagement.createUser(new CreateUserCommand(
                "E2001", "dict_user", "字典用户", null, null, null, 1, true, null,
                dept.id(), List.of(), Map.of("employee_level", "P6")));
        assertThat(user.dicts()).containsEntry("employee_level", "P6");
        assertThat(dictionary.storedValues(DictionaryTypes.USER, user.id()))
                .containsEntry("employee_level", "P6");
        assertThat(dictionary.updateReplaceCount()).isZero();

        userManagement.updateUser(user.id(), new UpdateUserCommand(
                "dict_user", "字典用户", null, null, null, 1, dept.id(), List.of(), null));
        assertThat(dictionary.storedValues(DictionaryTypes.USER, user.id()))
                .containsEntry("employee_level", "P6");
        assertThat(dictionary.updateReplaceCount()).isEqualTo(1);

        UserDetail updated = userManagement.updateUser(user.id(), new UpdateUserCommand(
                "dict_user", "字典用户", null, null, null, 1, dept.id(), List.of(),
                Map.of("employee_level", "P7")));
        assertThat(updated.dicts()).containsEntry("employee_level", "P7");
        assertThat(dictionary.updateReplaceCount()).isEqualTo(2);

        UserDetail archived = userManagement.setArchived(user.id(), true);
        assertThat(archived.archived()).isTrue();
        assertThat(archived.dicts()).containsEntry("employee_level", "P7");
        UserDetail restored = userManagement.setArchived(user.id(), false);
        assertThat(restored.dicts()).containsEntry("employee_level", "P7");

        dictionary.failNextReplace(new IllegalStateException("dict failure"));
        assertThatThrownBy(() -> userManagement.updateUser(user.id(), new UpdateUserCommand(
                "changed_name", "字典用户", null, null, null, 1, dept.id(), List.of(),
                Map.of("employee_level", "P8"))))
                .isInstanceOf(IllegalStateException.class);
        UserDetail afterFailure = userManagement.getUser(user.id());
        assertThat(afterFailure.username()).isEqualTo("dict_user");
        assertThat(afterFailure.dicts()).containsEntry("employee_level", "P7");

        dictionary.failNextReplace(new IllegalStateException("dict failure"));
        assertThatThrownBy(() -> userManagement.createUser(new CreateUserCommand(
                "E2002", "dict_user2", "失败用户", null, null, null, 1, true, null,
                dept.id(), List.of(), Map.of("employee_level", "P6"))))
                .isInstanceOf(IllegalStateException.class);
        assertThat(userDirectory.findByEmployeeNo("E2002")).isEmpty();
        assertThat(count("ud_user", "employee_no", "E2002")).isZero();
    }

    private int count(String table, String column, String value) {
        Integer count = jdbcClient.sql("SELECT COUNT(*) FROM " + table + " WHERE " + column + " = ?")
                .param(value).query(Integer.class).single();
        return count == null ? 0 : count;
    }
}
