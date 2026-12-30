package com.cu.identityhub.host.userdirectory.internal;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.cu.identityhub.core.exception.ErrorDefinition;
import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.file.StoreFileCommand;
import com.cu.identityhub.host.file.FileStreamConsumer;
import com.cu.identityhub.host.file.StoredFileView;
import com.cu.identityhub.host.userdirectory.BindAvatarCommand;
import com.cu.identityhub.host.userdirectory.UserAvatarBizType;
import com.cu.identityhub.host.userdirectory.CreateDepartmentCommand;
import com.cu.identityhub.host.userdirectory.CreateUserCommand;
import com.cu.identityhub.host.userdirectory.DepartmentDetail;
import com.cu.identityhub.host.userdirectory.DepartmentErrors;
import com.cu.identityhub.host.userdirectory.OrganizationManagement;
import com.cu.identityhub.host.userdirectory.PasswordCredentialManager;
import com.cu.identityhub.host.userdirectory.UpdateUserCommand;
import com.cu.identityhub.host.userdirectory.UserDetail;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserDirectoryException;
import com.cu.identityhub.host.userdirectory.UserErrors;
import com.cu.identityhub.host.userdirectory.UserManagement;
import com.cu.identityhub.host.userdirectory.UserPage;
import com.cu.identityhub.host.userdirectory.UserQuery;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证用户管理创建、查询、分页、状态迁移、密码和部门关系。
 *
 * @author kewen
 * @since 2026-12-08
 */
class DefaultUserManagementTest {

    private static final SnowflakeIdGenerator ID_GENERATOR = new SnowflakeIdGenerator(1, 1);
    private static final IdentifierGenerator IDENTIFIER_GENERATOR = entity -> ID_GENERATOR.nextId();

    @TempDir
    Path tempDir;

    @Test
    void createsUserWithPrimaryAndPartTimeDepartments() throws Exception {
        Fixture fixture = fixture();
        DepartmentDetail rd = createDept(fixture, "D001", "研发部", 0L);
        DepartmentDetail ops = createDept(fixture, "D002", "运维部", 0L);

        UserDetail detail = fixture.userManagement().createUser(new CreateUserCommand(
                "E0001", "admin", "Administrator", "Admin", "admin@example.com",
                "13800000001", 1, true, "admin123", rd.id(), List.of(ops.id()), null));

        assertThat(detail.employeeNo()).isEqualTo("E0001");
        assertThat(detail.displayName()).isEqualTo("Admin");
        assertThat(detail.departments()).hasSize(2);
        assertThat(detail.departments().get(0).deptCode()).isEqualTo("D001");
        assertThat(detail.departments().get(0).primary()).isTrue();
        assertThat(detail.departments().get(1).deptCode()).isEqualTo("D002");
        assertThat(detail.departments().get(1).primary()).isFalse();
        assertThat(detail.passwordConfigured()).isTrue();
        assertThat(detail.credentialEnabled()).isTrue();

        assertThat(fixture.directory().findByEmployeeNo("E0001")).isPresent();
        assertThat(fixture.credentialStore().findByUserId(detail.id())).isPresent();
        assertThat(encoder().matches("admin123",
                fixture.credentialStore().findByUserId(detail.id()).orElseThrow().getPasswordHash()))
                .isTrue();
    }

    @Test
    void createsExternalOnlyUserWithoutPassword() throws Exception {
        Fixture fixture = fixture();
        DepartmentDetail rd = createDept(fixture, "D001", "研发部", 0L);

        UserDetail detail = fixture.userManagement().createUser(new CreateUserCommand(
                "E0002", "user1", "Test User", null, "user1@example.com",
                null, 1, true, null, rd.id(), List.of(), null));

        assertThat(detail.passwordConfigured()).isFalse();
        assertThat(detail.credentialEnabled()).isTrue();
        assertThat(fixture.credentialStore().findByUserId(detail.id())).isPresent();
        assertThat(fixture.credentialStore().findByUserId(detail.id()).orElseThrow().getPasswordHash())
                .isNull();
    }

    @Test
    void rejectsDuplicateFieldsMissingDepartmentAndDuplicateAssignments() throws Exception {
        Fixture fixture = fixture();
        DepartmentDetail rd = createDept(fixture, "D001", "研发部", 0L);
        DepartmentDetail ops = createDept(fixture, "D002", "运维部", 0L);
        UserManagement management = fixture.userManagement();

        management.createUser(new CreateUserCommand(
                "E0001", "admin", "Administrator", "Admin", "admin@example.com",
                "13800000001", 1, true, "admin123", rd.id(), List.of(), null));

        assertCode(() -> management.createUser(new CreateUserCommand(
                "E0001", "other", "Other", null, null, null, 1, true, null, rd.id(), List.of(), null)),
                UserErrors.USER_ALREADY_EXISTS, "employeeNo");
        assertCode(() -> management.createUser(new CreateUserCommand(
                "E0002", "admin", "Other", null, null, null, 1, true, null, rd.id(), List.of(), null)),
                UserErrors.USER_ALREADY_EXISTS, "username");
        assertCode(() -> management.createUser(new CreateUserCommand(
                "E0003", "other", "Other", null, "admin@example.com", null, 1, true, null, rd.id(), List.of(), null)),
                UserErrors.USER_ALREADY_EXISTS, "email");
        assertCode(() -> management.createUser(new CreateUserCommand(
                "E0004", "other2", "Other", null, null, "13800000001", 1, true, null, rd.id(), List.of(), null)),
                UserErrors.USER_ALREADY_EXISTS, "phone");
        assertCode(() -> management.createUser(new CreateUserCommand(
                "E0005", "other3", "Other", null, null, null, 1, true, null, 999L, List.of(), null)),
                DepartmentErrors.DEPARTMENT_NOT_FOUND, "deptId");
        assertCode(() -> management.createUser(new CreateUserCommand(
                "E0006", "other4", "Other", null, null, null, 1, true, null, rd.id(), List.of(ops.id(), ops.id()), null)),
                UserErrors.DUPLICATE_DEPARTMENT_ASSIGNMENT, "deptIds");
        assertCode(() -> management.createUser(new CreateUserCommand(
                "E0007", "other5", "Other", null, null, null, 1, true, null, rd.id(), List.of(rd.id()), null)),
                UserErrors.DUPLICATE_DEPARTMENT_ASSIGNMENT, "deptIds");

        fixture.organizationManagement().archiveDepartment(ops.id());
        assertCode(() -> management.createUser(new CreateUserCommand(
                "E0008", "other6", "Other", null, null, null, 1, true, null, ops.id(), List.of(), null)),
                DepartmentErrors.DEPARTMENT_NOT_FOUND, "deptId");

        // 所有失败都发生在写库前或事务回滚后，不能留下半条用户记录。
        assertThat(count(fixture.jdbcClient(), "ud_user")).isEqualTo(1);
    }

    @Test
    void uniqueIndexesRejectDuplicatePrimaryAndDepartmentPair() throws Exception {
        Fixture fixture = fixture();
        DepartmentDetail rd = createDept(fixture, "D001", "研发部", 0L);
        DepartmentDetail ops = createDept(fixture, "D002", "运维部", 0L);
        UserDetail user = fixture.userManagement().createUser(new CreateUserCommand(
                "E0001", "admin", "Administrator", "Admin", null, null, 1, true, null,
                rd.id(), List.of(), null));

        assertThatThrownBy(() -> fixture.jdbcClient().sql("""
                        INSERT INTO ud_user_dept (id, user_id, dept_id, is_primary, create_time, update_time)
                        VALUES (2, :userId, :deptId, 1, 1, 1)
                        """).param("userId", user.id()).param("deptId", ops.id()).update())
                .isInstanceOf(DataAccessException.class);

        assertThatThrownBy(() -> fixture.jdbcClient().sql("""
                        INSERT INTO ud_user_dept (id, user_id, dept_id, is_primary, create_time, update_time)
                        VALUES (3, :userId, :deptId, 0, 1, 1)
                        """).param("userId", user.id()).param("deptId", rd.id()).update())
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void listsSearchesFiltersAndPaginates() throws Exception {
        Fixture fixture = fixture();
        DepartmentDetail rd = createDept(fixture, "D001", "研发部", 0L);
        DepartmentDetail sub = createDept(fixture, "D0011", "平台组", rd.id());
        DepartmentDetail ops = createDept(fixture, "D002", "运维部", 0L);
        UserManagement management = fixture.userManagement();

        UserDetail admin = management.createUser(new CreateUserCommand(
                "E0001", "admin", "Administrator", "Admin", "admin@example.com",
                null, 1, true, null, rd.id(), List.of(), null));
        UserDetail user1 = management.createUser(new CreateUserCommand(
                "E0002", "user1", "Test User", "User One", "user1@example.com",
                null, 1, true, null, sub.id(), List.of(), null));
        UserDetail archived = management.createUser(new CreateUserCommand(
                "E0003", "kewen", "Kewen", "Kewen", "kewen@example.com",
                null, 1, true, null, ops.id(), List.of(), null));
        management.setArchived(archived.id(), true);

        UserPage keywordPage = management.listUsers(
                new UserQuery("user1", null, false, null, null, null, null, 1, 10));
        assertThat(keywordPage.items()).extracting(item -> item.employeeNo()).containsExactly("E0002");
        assertThat(keywordPage.total()).isEqualTo(1);

        UserPage directDept = management.listUsers(
                new UserQuery(null, rd.id(), false, null, null, null, null, 1, 10));
        assertThat(directDept.items()).extracting(item -> item.employeeNo()).containsExactly("E0001");

        UserPage subtree = management.listUsers(
                new UserQuery(null, rd.id(), true, null, null, null, null, 1, 10));
        assertThat(subtree.items()).extracting(item -> item.employeeNo())
                .containsExactly("E0001", "E0002");

        UserPage archivedPage = management.listUsers(
                new UserQuery(null, null, false, null, null, null, true, 1, 10));
        assertThat(archivedPage.items()).extracting(item -> item.employeeNo()).containsExactly("E0003");

        UserPage firstPage = management.listUsers(
                new UserQuery(null, null, false, null, null, null, null, 1, 1));
        assertThat(firstPage.total()).isEqualTo(2);
        assertThat(firstPage.items()).hasSize(1);
        UserPage secondPage = management.listUsers(
                new UserQuery(null, null, false, null, null, null, null, 2, 1));
        assertThat(secondPage.items()).hasSize(1);
        assertThat(secondPage.items().get(0).employeeNo()).isEqualTo("E0002");

        assertThat(admin.id()).isPositive();
        assertThat(user1.id()).isPositive();
    }

    @Test
    void filtersByPrimaryDepartmentOnly() throws Exception {
        Fixture fixture = fixture();
        DepartmentDetail rd = createDept(fixture, "D001", "研发部", 0L);
        DepartmentDetail ops = createDept(fixture, "D002", "运维部", 0L);
        UserManagement management = fixture.userManagement();
        management.createUser(new CreateUserCommand(
                "E0001", "admin", "Administrator", "Admin", null, null, 1, true, null,
                rd.id(), List.of(ops.id()), null));

        UserPage anyRelation = management.listUsers(
                new UserQuery(null, ops.id(), false, null, null, null, null, 1, 10));
        assertThat(anyRelation.items()).extracting(item -> item.employeeNo()).containsExactly("E0001");

        UserPage primaryOnlyOnPartTimeDept = management.listUsers(
                new UserQuery(null, ops.id(), false, true, null, null, null, 1, 10));
        assertThat(primaryOnlyOnPartTimeDept.items()).isEmpty();

        UserPage primaryOnlyOnPrimaryDept = management.listUsers(
                new UserQuery(null, rd.id(), false, true, null, null, null, 1, 10));
        assertThat(primaryOnlyOnPrimaryDept.items()).extracting(item -> item.employeeNo())
                .containsExactly("E0001");
    }

    @Test
    void updatesDepartmentsAndStatusTransitions() throws Exception {
        Fixture fixture = fixture();
        DepartmentDetail rd = createDept(fixture, "D001", "研发部", 0L);
        DepartmentDetail ops = createDept(fixture, "D002", "运维部", 0L);
        UserManagement management = fixture.userManagement();
        UserDetail user = management.createUser(new CreateUserCommand(
                "E0001", "admin", "Administrator", "Admin", null, null, 1, true, "admin123",
                rd.id(), List.of(), null));

        UserDetail updated = management.updateUser(user.id(), new UpdateUserCommand(
                "admin2", "Administrator 2", "Admin2", null, null, 2, ops.id(), List.of(rd.id()), null));
        assertThat(updated.username()).isEqualTo("admin2");
        assertThat(updated.employeeNo()).isEqualTo("E0001");
        assertThat(updated.displayName()).isEqualTo("Admin2");
        assertThat(updated.gender()).isEqualTo(2);
        assertThat(updated.departments().get(0).deptCode()).isEqualTo("D002");
        assertThat(updated.departments().get(0).primary()).isTrue();
        assertThat(updated.departments().get(1).deptCode()).isEqualTo("D001");

        assertThat(management.setEnabled(user.id(), false).enabled()).isFalse();
        assertThat(management.setLocked(user.id(), true).locked()).isTrue();
        assertThat(management.setArchived(user.id(), true).archived()).isTrue();
        assertThat(management.setArchived(user.id(), false).archived()).isFalse();

        assertCode(() -> management.getUser(999L),
                UserErrors.USER_NOT_FOUND, "id");
    }

    @Test
    void clearsOptionalProfileFields() throws Exception {
        Fixture fixture = fixture();
        DepartmentDetail rd = createDept(fixture, "D001", "研发部", 0L);
        UserManagement management = fixture.userManagement();
        UserDetail user = management.createUser(new CreateUserCommand(
                "E0001", "admin", "Administrator", "Admin", "admin@example.com",
                "13800000001", 1, true, null, rd.id(), List.of(), null));

        UserDetail updated = management.updateUser(user.id(), new UpdateUserCommand(
                "admin", null, null, null, null, null, rd.id(), List.of(), null));

        assertThat(updated.name()).isNull();
        assertThat(updated.nickName()).isNull();
        assertThat(updated.email()).isNull();
        assertThat(updated.phone()).isNull();
        assertThat(updated.gender()).isNull();
    }

    @Test
    void resetsPasswordAndTogglesCredential() throws Exception {
        Fixture fixture = fixture();
        DepartmentDetail rd = createDept(fixture, "D001", "研发部", 0L);
        UserManagement management = fixture.userManagement();
        UserDetail user = management.createUser(new CreateUserCommand(
                "E0001", "admin", "Administrator", "Admin", null, null, 1, true, "admin123",
                rd.id(), List.of(), null));

        management.resetPassword(user.id(), "new-password");
        PasswordEncoder encoder = encoder();
        String hash = fixture.credentialStore().findByUserId(user.id()).orElseThrow().getPasswordHash();
        assertThat(encoder.matches("admin123", hash)).isFalse();
        assertThat(encoder.matches("new-password", hash)).isTrue();

        management.setCredentialEnabled(user.id(), false);
        assertThat(fixture.credentialStore().findByUserId(user.id()).orElseThrow().isEnabled()).isFalse();
        assertThat(management.getUser(user.id()).credentialEnabled()).isFalse();
    }

    @Test
    void bindAvatarSelfSuccessAndDeletesOldAvatar() throws Exception {
        Fixture fixture = fixture();
        DepartmentDetail rd = createDept(fixture, "D001", "研发部", 0L);
        UserDetail user = fixture.userManagement().createUser(new CreateUserCommand(
                "E0001", "user1", "Test User", null, "user1@example.com",
                null, 1, true, null, rd.id(), List.of(), null));

        fixture.files().add(avatarView(101L, user.id()));
        UserDetail first = fixture.userManagement().bindAvatar(
                new BindAvatarCommand(user.id(), 101L, user.id(), false));
        assertThat(first.avatarFileId()).isEqualTo(101L);

        fixture.files().add(avatarView(102L, user.id()));
        UserDetail second = fixture.userManagement().bindAvatar(
                new BindAvatarCommand(user.id(), 102L, user.id(), false));
        assertThat(second.avatarFileId()).isEqualTo(102L);
        assertThat(fixture.files().deletedIds()).containsExactly(101L);
    }

    @Test
    void bindAvatarRejectsOtherUsersFile() throws Exception {
        Fixture fixture = fixture();
        DepartmentDetail rd = createDept(fixture, "D001", "研发部", 0L);
        UserDetail user = fixture.userManagement().createUser(new CreateUserCommand(
                "E0001", "user1", "Test User", null, "user1@example.com",
                null, 1, true, null, rd.id(), List.of(), null));
        fixture.files().add(avatarView(201L, user.id() + 100));

        assertCode(() -> fixture.userManagement().bindAvatar(
                        new BindAvatarCommand(user.id(), 201L, user.id(), false)),
                UserErrors.AVATAR_FILE_INVALID, "avatarFileId");
        assertThat(fixture.userManagement().getUser(user.id()).avatarFileId()).isNull();
    }

    @Test
    void bindAvatarRejectsWrongBizTypeAndMissingFile() throws Exception {
        Fixture fixture = fixture();
        DepartmentDetail rd = createDept(fixture, "D001", "研发部", 0L);
        UserDetail user = fixture.userManagement().createUser(new CreateUserCommand(
                "E0001", "user1", "Test User", null, "user1@example.com",
                null, 1, true, null, rd.id(), List.of(), null));
        fixture.files().add(new StoredFileView(301L, "icon.png", "image/png", 10L,
                "0".repeat(64), "application-icon", user.id(), "local", 1L));

        assertCode(() -> fixture.userManagement().bindAvatar(
                        new BindAvatarCommand(user.id(), 301L, user.id(), false)),
                UserErrors.AVATAR_FILE_INVALID, "avatarFileId");
        assertCode(() -> fixture.userManagement().bindAvatar(
                        new BindAvatarCommand(user.id(), 999L, user.id(), false)),
                UserErrors.AVATAR_FILE_INVALID, "avatarFileId");
    }

    @Test
    void bindAvatarAsAdministratorAllowsAdminUploadedFile() throws Exception {
        Fixture fixture = fixture();
        DepartmentDetail rd = createDept(fixture, "D001", "研发部", 0L);
        UserDetail user = fixture.userManagement().createUser(new CreateUserCommand(
                "E0001", "user1", "Test User", null, "user1@example.com",
                null, 1, true, null, rd.id(), List.of(), null));
        fixture.files().add(avatarView(401L, 999L));

        UserDetail bound = fixture.userManagement().bindAvatar(
                new BindAvatarCommand(user.id(), 401L, 999L, true));
        assertThat(bound.avatarFileId()).isEqualTo(401L);
    }

    /** 构造头像文件视图（假件用）。 */
    private StoredFileView avatarView(long fileId, long uploadedBy) {
        return new StoredFileView(fileId, "avatar.png", "image/png", 10L,
                "0".repeat(64), UserAvatarBizType.USER_AVATAR, uploadedBy, "local", 1L);
    }

    private DepartmentDetail createDept(Fixture fixture, String code, String name, long parentId) {
        return fixture.organizationManagement().createDepartment(
                new CreateDepartmentCommand(code, name, parentId, 0, null));
    }

    private void assertCode(Runnable action, ErrorDefinition definition, String field) {
        assertThatThrownBy(action::run)
                .isInstanceOf(UserDirectoryException.class)
                .satisfies(error -> {
                    UserDirectoryException exception = (UserDirectoryException) error;
                    assertThat(exception.getCode()).isEqualTo(definition.code());
                    assertThat(exception.getField()).isEqualTo(field);
                });
    }

    private Fixture fixture() throws Exception {
        Path database = Files.createTempFile(tempDir, "ud-user-management", ".db");
        MybatisTestSupport.Context context = MybatisTestSupport.mysql(
                UdUserMapper.class, UdUserCredentialMapper.class,
                UdDeptMapper.class, UdUserDeptMapper.class, UdSettingMapper.class);
        JdbcClient jdbcClient = context.jdbcClient();
        DataSourceTransactionManager transactionManager = new DataSourceTransactionManager(context.dataSource());
        PasswordEncoder encoder = encoder();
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
                        new MybatisUdSettingRepository(context.mapper(UdSettingMapper.class), IDENTIFIER_GENERATOR),
                        transactionManager));
        FakeFileStorageService files = new FakeFileStorageService();
        UserManagement userManagement = new DefaultUserManagement(
                userManagementRepository, organizationRepository, credentialManager, transactionManager, files, com.cu.identityhub.test.support.NoopDictionaryValueService.INSTANCE);
        OrganizationManagement organizationManagement = new DefaultOrganizationManagement(
                organizationRepository, transactionManager, com.cu.identityhub.test.support.NoopDictionaryValueService.INSTANCE);
        return new Fixture(
                jdbcClient,
                userManagement,
                organizationManagement,
                new DefaultUserDirectory(userRepository),
                credentialRepository,
                files);
    }

    private PasswordEncoder encoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    private int count(JdbcClient jdbcClient, String table) {
        Integer count = jdbcClient.sql("SELECT COUNT(*) FROM " + table).query(Integer.class).single();
        return count == null ? 0 : count;
    }

    private record Fixture(JdbcClient jdbcClient, UserManagement userManagement,
                           OrganizationManagement organizationManagement,
                           UserDirectory directory, MybatisPasswordCredentialRepository credentialStore,
                           FakeFileStorageService files) {
    }

    /** 内存文件服务假件：只记录元数据与删除调用，供头像绑定用例断言。 */
    private static final class FakeFileStorageService implements FileStorageService {

        private final Map<Long, StoredFileView> files = new HashMap<>();
        private final List<Long> deleted = new ArrayList<>();

        void add(StoredFileView view) {
            files.put(view.id(), view);
        }

        List<Long> deletedIds() {
            return deleted;
        }

        @Override
        public StoredFileView store(StoreFileCommand command) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void read(long fileId, FileStreamConsumer consumer) throws IOException {
            StoredFileView view = files.get(fileId);
            consumer.accept(view, new ByteArrayInputStream(new byte[0]));
        }

        @Override
        public Optional<StoredFileView> getMetadata(long fileId) {
            return Optional.ofNullable(files.get(fileId));
        }

        @Override
        public void delete(long fileId) {
            deleted.add(fileId);
            files.remove(fileId);
        }
    }
}
