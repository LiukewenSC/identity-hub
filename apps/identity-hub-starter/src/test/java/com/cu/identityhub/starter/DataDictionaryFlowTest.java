package com.cu.identityhub.starter;

import com.cu.identityhub.host.dictionary.CreateDictionaryDefinitionCommand;
import com.cu.identityhub.host.dictionary.DictionaryDefinitionService;
import com.cu.identityhub.host.dictionary.DictionaryDefinitionView;
import com.cu.identityhub.host.permission.CreateRoleCommand;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.permission.RoleDetailView;
import com.cu.identityhub.host.permission.RoleService;
import com.cu.identityhub.host.permission.RoleView;
import com.cu.identityhub.host.userdirectory.CreateDepartmentCommand;
import com.cu.identityhub.host.userdirectory.CreateUserCommand;
import com.cu.identityhub.host.userdirectory.DepartmentDetail;
import com.cu.identityhub.host.userdirectory.OrganizationManagement;
import com.cu.identityhub.host.userdirectory.UpdateUserCommand;
import com.cu.identityhub.host.userdirectory.UserDetail;
import com.cu.identityhub.host.userdirectory.UserManagement;
import com.cu.identityhub.test.support.MySqlTestSchema;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 数据字典端到端流程：经完整 starter 装配验证定义管理、加密落库、业务对象读写、归档保留与删除清理。
 *
 * @author kewen
 * @since 2026-12-30
 */
@SpringBootTest
class DataDictionaryFlowTest {

    /** 独立测试 schema，含中央 schema 与基础种子。 */
    private static final MySqlTestSchema SCHEMA = MySqlTestSchema.create();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", SCHEMA::jdbcUrl);
        registry.add("spring.datasource.username", SCHEMA::username);
        registry.add("spring.datasource.password", SCHEMA::password);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "1");
    }

    @AfterAll
    static void dropSchema() {
        SCHEMA.close();
    }

    @Autowired
    private DictionaryDefinitionService definitions;

    @Autowired
    private UserManagement users;

    @Autowired
    private OrganizationManagement organizations;

    @Autowired
    private PermissionSystemService permissionSystems;

    @Autowired
    private RoleService roles;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void definitionsValuesEncryptionLifecycleAndCascadeWorkTogether() {
        DictionaryDefinitionView level = definitions.create(new CreateDictionaryDefinitionCommand(
                "USER", "e2e_level", "职级", "TEXT", 10, null, null, false, "P6", null));
        DictionaryDefinitionView secret = definitions.create(new CreateDictionaryDefinitionCommand(
                "USER", "e2e_secret", "保密信息", "TEXT", 20, null, null, true, "default-secret", null));
        DictionaryDefinitionView flag = definitions.create(new CreateDictionaryDefinitionCommand(
                "ROLE", "e2e_flag", "敏感角色", "BOOLEAN", null, null, null, false, "false", null));
        DictionaryDefinitionView costCenter = definitions.create(new CreateDictionaryDefinitionCommand(
                "DEPT", "e2e_cost_center", "成本中心", "TEXT", 10, null, null, false, null, null));

        DepartmentDetail dept = organizations.createDepartment(new CreateDepartmentCommand(
                "E2E-D1", "数据字典测试部", 0L, 1, Map.of("e2e_cost_center", "CC-01")));
        assertThat(dept.dicts()).containsEntry("e2e_cost_center", "CC-01");

        UserDetail user = users.createUser(new CreateUserCommand(
                "E2E-EMP1", "e2e_dict_user", "字典测试用户", null, null, null, 1, true, null,
                dept.id(), List.of(), Map.of("e2e_level", "P7", "e2e_secret", "my-secret")));
        assertThat(user.dicts()).containsEntry("e2e_level", "P7").containsEntry("e2e_secret", "my-secret");
        String storedSecret = jdbc.sql(
                        "SELECT target_value FROM dict_value WHERE dict_id = ? AND target_id = ?")
                .param(secret.id()).param(user.id()).query(String.class).single();
        assertThat(storedSecret).startsWith("ihc1.AES_256_GCM.dictionary.dict-v1.")
                .doesNotContain("my-secret");
        assertThat(definitions.list("USER")).filteredOn(item -> item.id() == secret.id()).singleElement()
                .extracting(DictionaryDefinitionView::defaultValue).isEqualTo("default-secret");

        users.updateUser(user.id(), new UpdateUserCommand(
                "e2e_dict_user", "字典测试用户", null, null, null, 1, dept.id(), List.of(),
                Map.of("e2e_level", "P8", "e2e_secret", "")));
        UserDetail updated = users.getUser(user.id());
        assertThat(updated.dicts()).containsEntry("e2e_level", "P8")
                .containsEntry("e2e_secret", "default-secret");
        assertThat(jdbc.sql("SELECT COUNT(*) FROM dict_value WHERE dict_id = ? AND target_id = ?")
                .param(secret.id()).param(user.id()).query(Integer.class).single()).isZero();

        users.updateUser(user.id(), new UpdateUserCommand(
                "e2e_dict_user", "字典测试用户", null, null, null, 1, dept.id(), List.of(), null));
        assertThat(users.getUser(user.id()).dicts()).containsEntry("e2e_level", "P8");

        assertThat(users.setArchived(user.id(), true).dicts()).containsEntry("e2e_level", "P8");
        assertThat(users.setArchived(user.id(), false).dicts()).containsEntry("e2e_level", "P8");

        PermissionSystemView builtin = permissionSystems.findBuiltin();
        RoleView role = roles.create(builtin.id(), new CreateRoleCommand(
                "e2e-dict-role", "字典测试角色", null, Map.of("e2e_flag", "true")));
        RoleDetailView roleDetail = roles.getDetail(builtin.id(), role.id());
        assertThat(roleDetail.dicts()).containsEntry("e2e_flag", "true");
        assertThat(roles.list(builtin.id())).extracting(RoleView::id).contains(role.id());
        roles.delete(builtin.id(), role.id());
        assertThat(jdbc.sql("SELECT COUNT(*) FROM dict_value WHERE dict_id = ? AND target_id = ?")
                .param(flag.id()).param(role.id()).query(Integer.class).single()).isZero();

        definitions.delete(costCenter.id());
        assertThat(jdbc.sql("SELECT COUNT(*) FROM dict_value WHERE dict_id = ?")
                .param(costCenter.id()).query(Integer.class).single()).isZero();
        assertThat(organizations.getDepartment(dept.id()).dicts()).doesNotContainKey("e2e_cost_center");

        definitions.delete(level.id());
        assertThat(definitions.list("USER")).extracting(DictionaryDefinitionView::id).doesNotContain(level.id());
    }
}
