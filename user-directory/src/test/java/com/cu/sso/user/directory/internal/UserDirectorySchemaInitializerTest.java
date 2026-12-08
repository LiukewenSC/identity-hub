package com.cu.sso.user.directory.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证新表建表、根部门预置、无外键约束和旧库拒绝逻辑。
 *
 * @author kewen
 * @since 2026-12-08
 */
class UserDirectorySchemaInitializerTest {

    @TempDir
    Path tempDir;

    @Test
    void createsFourTablesWithoutForeignKeysAndSingleRootDepartment() throws Exception {
        JdbcClient jdbcClient = jdbcClient();
        UserDirectorySchemaInitializer initializer = new UserDirectorySchemaInitializer(jdbcClient);

        initializer.initialize();
        initializer.initialize();

        assertThat(jdbcClient.sql("""
                SELECT COUNT(*) FROM ud_dept WHERE id = 0 AND parent_id = 0 AND dept_code = 'ROOT'
                """).query(Integer.class).single()).isEqualTo(1);

        List<String> tableSql = jdbcClient.sql("""
                        SELECT sql FROM sqlite_master
                        WHERE type = 'table'
                          AND name IN ('ud_user', 'ud_user_credential', 'ud_dept', 'ud_user_dept')
                        """)
                .query(String.class)
                .list();

        assertThat(tableSql).hasSize(4);
        assertThat(tableSql).allSatisfy(sql -> {
            assertThat(sql.toUpperCase()).doesNotContain("FOREIGN KEY");
            assertThat(sql.toUpperCase()).doesNotContain("REFERENCES");
        });
    }

    @Test
    void rejectsLegacyUdAccountSchemaWithRebuildHint() throws Exception {
        JdbcClient jdbcClient = jdbcClient();
        jdbcClient.sql("""
                CREATE TABLE ud_account (
                  uuid TEXT PRIMARY KEY,
                  username TEXT NOT NULL
                )
                """).update();

        UserDirectorySchemaInitializer initializer = new UserDirectorySchemaInitializer(jdbcClient);

        assertThatThrownBy(initializer::initialize)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("data/login-demo.db");
    }

    private JdbcClient jdbcClient() throws Exception {
        Path database = Files.createTempFile(tempDir, "ud-schema", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        return JdbcClient.create(dataSource);
    }
}
