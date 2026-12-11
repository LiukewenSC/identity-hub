package com.cu.identityhub.kernel.support;

import com.cu.identityhub.test.support.MySqlTestSchema;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证授权六表的 schema、唯一键、JSON 操作目录和内置权限系统种子。
 *
 * @author kewen
 * @since 2026-12-10
 */
class AuthzSchemaSmokeTest {

    @Test
    void authzTablesSupportCrudAndSeedIsIdempotent() {
        try (MySqlTestSchema schema = MySqlTestSchema.create()) {
            JdbcClient jdbc = JdbcClient.create(schema.dataSource());

            Integer builtinCount = jdbc.sql("""
                            SELECT COUNT(*) FROM authz_permission_system
                            WHERE code = 'identity-hub' AND builtin = 1
                            """)
                    .query(Integer.class)
                    .single();
            assertThat(builtinCount).isEqualTo(1);

            jdbc.sql("""
                            INSERT INTO authz_permission_system
                              (id, code, name, description, builtin, enabled, create_time, update_time)
                            VALUES (80001, 'hr', '人力资源', NULL, 0, 1, 1, 1)
                            """)
                    .update();
            jdbc.sql("""
                            INSERT INTO authz_role
                              (id, system_id, code, name, description, enabled, create_time, update_time)
                            VALUES (80002, 80001, 'admin', '管理员', NULL, 1, 1, 1)
                            """)
                    .update();
            jdbc.sql("""
                            INSERT INTO authz_function
                              (id, system_id, code, name, description, operations, enabled, create_time, update_time)
                            VALUES (80003, 80001, 'user', '用户管理', NULL,
                                    '[{"code":"read","name":"查看"},{"code":"create","name":"新建"}]', 1, 1, 1)
                            """)
                    .update();
            jdbc.sql("""
                            INSERT INTO authz_function_grant
                              (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
                            VALUES (80004, 80001, 80003, 'read', 'hr:ROLE:admin', NULL, 1, 1)
                            """)
                    .update();
            jdbc.sql("""
                            INSERT INTO authz_user_role
                              (id, system_id, user_id, role_id, create_time, update_time)
                            VALUES (80005, 80001, 30001, 80002, 1, 1)
                            """)
                    .update();
            jdbc.sql("""
                            INSERT INTO authz_menu
                              (id, system_id, parent_id, code, name, type, path, sort_order, hidden,
                               function_id, operation_code, deleted, create_time, update_time)
                            VALUES (80006, 80001, 0, 'hr.employees', '员工管理', 'MENU', '/hr/employees', 1, 0,
                                    80003, 'read', 0, 1, 1)
                            """)
                    .update();

            String operations = jdbc.sql("SELECT operations FROM authz_function WHERE id = 80003")
                    .query(String.class)
                    .single();
            assertThat(operations).contains("\"read\"").contains("\"create\"");

            Integer grantCount = jdbc.sql("""
                            SELECT COUNT(*) FROM authz_function_grant
                            WHERE system_id = 80001 AND function_id = 80003 AND operation_code = 'read'
                            """)
                    .query(Integer.class)
                    .single();
            assertThat(grantCount).isEqualTo(1);

            assertThatThrownBy(() -> jdbc.sql("""
                            INSERT INTO authz_role
                              (id, system_id, code, name, description, enabled, create_time, update_time)
                            VALUES (80007, 80001, 'admin', '重复管理员', NULL, 1, 1, 1)
                            """)
                    .update())
                    .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);

            jdbc.sql("""
                            INSERT INTO authz_permission_system
                              (id, code, name, description, builtin, enabled, create_time, update_time)
                            VALUES (80008, 'crm', '客户', NULL, 0, 1, 1, 1)
                            """)
                    .update();
            jdbc.sql("""
                            INSERT INTO authz_role
                              (id, system_id, code, name, description, enabled, create_time, update_time)
                            VALUES (80009, 80008, 'admin', '管理员', NULL, 1, 1, 1)
                            """)
                    .update();

            jdbc.sql("UPDATE application_plugin_instance SET system_id = 80001 WHERE id = 10001")
                    .update();
            Long boundSystemId = jdbc.sql("SELECT system_id FROM application_plugin_instance WHERE id = 10001")
                    .query(Long.class)
                    .single();
            assertThat(boundSystemId).isEqualTo(80001L);

            ResourceDatabasePopulator populator = new ResourceDatabasePopulator(
                    new ClassPathResource("relation/sql/data.sql"));
            populator.setSqlScriptEncoding(StandardCharsets.UTF_8.name());
            populator.execute(schema.dataSource());

            Integer rebuiltBuiltin = jdbc.sql("""
                            SELECT COUNT(*) FROM authz_permission_system
                            WHERE code = 'identity-hub' AND builtin = 1
                            """)
                    .query(Integer.class)
                    .single();
            assertThat(rebuiltBuiltin).isEqualTo(1);
        }
    }
}
