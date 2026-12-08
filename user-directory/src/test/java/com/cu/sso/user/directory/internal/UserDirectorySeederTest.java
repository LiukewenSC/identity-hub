package com.cu.sso.user.directory.internal;

import com.cu.sso.user.directory.PasswordCredential;
import com.cu.sso.user.directory.internal.mapper.UdUserCredentialMapper;
import com.cu.sso.user.directory.internal.mapper.UdUserMapper;
import com.cu.sso.user.directory.internal.repository.MybatisPasswordCredentialRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证演示用户、部门、部门关系建表与幂等播种。
 *
 * @author kewen
 * @since 2026-12-06
 */
class UserDirectorySeederTest {

    @TempDir
    Path tempDir;

    @Test
    void seedsDemoUsersAndDepartmentsIdempotently() throws Exception {
        MybatisTestSupport.Context context = context();
        JdbcClient jdbcClient = context.jdbcClient();
        UserDirectorySchemaInitializer schemaInitializer = new UserDirectorySchemaInitializer(jdbcClient);
        UserDirectorySeeder seeder = new UserDirectorySeeder(jdbcClient, schemaInitializer);

        schemaInitializer.initialize();
        seeder.seed();
        seeder.seed();

        assertThat(count(jdbcClient, "ud_user")).isEqualTo(3);
        assertThat(count(jdbcClient, "ud_dept")).isEqualTo(4);
        assertThat(count(jdbcClient, "ud_user_dept")).isEqualTo(4);

        MybatisPasswordCredentialRepository credentialStore = new MybatisPasswordCredentialRepository(
                context.mapper(UdUserCredentialMapper.class),
                context.mapper(UdUserMapper.class));
        PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();

        long adminId = userId(jdbcClient, "E0001");
        PasswordCredential admin = credentialStore.findByUserId(adminId).orElseThrow();
        assertThat(admin.getUserId()).isEqualTo(adminId);
        assertThat(admin.isEnabled()).isTrue();
        assertThat(encoder.matches("admin123", admin.getPasswordHash())).isTrue();

        long user1Id = userId(jdbcClient, "E0002");
        PasswordCredential user1 = credentialStore.findByUserId(user1Id).orElseThrow();
        assertThat(encoder.matches("password1", user1.getPasswordHash())).isTrue();

        long kewenId = userId(jdbcClient, "E0003");
        PasswordCredential kewen = credentialStore.findByUserId(kewenId).orElseThrow();
        assertThat(encoder.matches("kewen123", kewen.getPasswordHash())).isTrue();
        assertThat(jdbcClient.sql("SELECT email FROM ud_user WHERE username = 'kewen'")
                .query(String.class).single()).isEqualTo("kewen@example.com");

        assertThat(count(jdbcClient, "ud_user_dept")).isEqualTo(4);
        assertThat(primaryDeptCode(jdbcClient, kewenId)).isEqualTo("D001");
        assertThat(jdbcClient.sql("""
                SELECT COUNT(*) FROM ud_user_dept ud
                JOIN ud_dept d ON d.id = ud.dept_id
                WHERE ud.user_id = :userId AND ud.is_primary = 0 AND d.dept_code = 'D002'
                """).param("userId", kewenId).query(Integer.class).single()).isEqualTo(1);
    }

    private MybatisTestSupport.Context context() throws Exception {
        Path database = Files.createTempFile(tempDir, "ud-seed", ".db");
        return MybatisTestSupport.sqlite(database, UdUserMapper.class, UdUserCredentialMapper.class);
    }

    private int count(JdbcClient jdbcClient, String table) {
        Integer count = jdbcClient.sql("SELECT COUNT(*) FROM " + table).query(Integer.class).single();
        return count == null ? 0 : count;
    }

    private long userId(JdbcClient jdbcClient, String employeeNo) {
        return jdbcClient.sql("SELECT id FROM ud_user WHERE employee_no = :employeeNo")
                .param("employeeNo", employeeNo)
                .query(Long.class)
                .single();
    }

    private String primaryDeptCode(JdbcClient jdbcClient, long userId) {
        return jdbcClient.sql("""
                        SELECT d.dept_code FROM ud_user_dept ud
                        JOIN ud_dept d ON d.id = ud.dept_id
                        WHERE ud.user_id = :userId AND ud.is_primary = 1
                        """)
                .param("userId", userId)
                .query(String.class)
                .single();
    }
}
