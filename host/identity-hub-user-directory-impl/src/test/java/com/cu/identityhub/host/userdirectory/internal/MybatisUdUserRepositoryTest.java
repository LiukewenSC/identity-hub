package com.cu.identityhub.host.userdirectory.internal;

import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserMapper;
import com.cu.identityhub.host.userdirectory.internal.repository.MybatisUdUserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证用户仓储支持数字 ID、工号、用户名、邮箱与手机号查询。
 *
 * @author kewen
 * @since 2026-12-06
 */
class MybatisUdUserRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void findsUsersByAllSupportedFields() {
        MybatisTestSupport.Context context = context();
        JdbcClient jdbcClient = context.jdbcClient();
        jdbcClient.sql("""
                INSERT INTO ud_user (id, employee_no, username, name, nick_name, email, phone, create_time, update_time)
                VALUES
                    (1, 'E0001', 'admin', 'Administrator', 'Admin', 'admin@example.com', '13800000001', 1, 1),
                    (2, 'E0002', 'user1', 'Test User One', 'User One', 'user1@example.com', '13800000002', 1, 1)
                """).update();

        MybatisUdUserRepository repository = repository(context);

        assertThat(repository.findByUsername("admin")).map(UdUser::getEmployeeNo).contains("E0001");
        assertThat(repository.findByEmployeeNo("E0002")).map(UdUser::getUsername).contains("user1");
        assertThat(repository.findByEmail("admin@example.com")).map(UdUser::getEmployeeNo).contains("E0001");
        assertThat(repository.findByPhone("13800000002")).map(UdUser::getEmployeeNo).contains("E0002");
        assertThat(repository.findById(1L)).map(UdUser::getUsername).contains("admin");
        assertThat(repository.findByUsername("missing")).isEmpty();
        assertThat(repository.findByEmail("missing@example.com")).isEmpty();
        assertThat(repository.findByPhone("00000000000")).isEmpty();
        assertThat(repository.findByUsername("")).isEmpty();
    }

    @Test
    void rejectsDuplicateNonNullPhoneButAllowsMultipleNullPhones() {
        MybatisTestSupport.Context context = context();
        JdbcClient jdbcClient = context.jdbcClient();
        jdbcClient.sql("""
                INSERT INTO ud_user (id, employee_no, username, phone, create_time, update_time)
                VALUES (1, 'E0001', 'admin', '13800000001', 1, 1)
                """).update();

        assertThatThrownBy(() -> jdbcClient.sql("""
                INSERT INTO ud_user (id, employee_no, username, phone, create_time, update_time)
                VALUES (2, 'E0002', 'user1', '13800000001', 1, 1)
                """).update())
                .isInstanceOf(DataAccessException.class);

        jdbcClient.sql("""
                INSERT INTO ud_user (id, employee_no, username, phone, create_time, update_time)
                VALUES
                    (3, 'E0003', 'null1', NULL, 1, 1),
                    (4, 'E0004', 'null2', NULL, 1, 1)
                """).update();

        MybatisUdUserRepository repository = repository(context);
        assertThat(repository.findByPhone("13800000001")).map(UdUser::getEmployeeNo)
                .contains("E0001");
        assertThat(jdbcClient.sql("""
                SELECT COUNT(*) FROM ud_user WHERE phone IS NULL
                """).query(Integer.class).single()).isEqualTo(2);
    }

    private MybatisUdUserRepository repository(MybatisTestSupport.Context context) {
        return new MybatisUdUserRepository(context.mapper(UdUserMapper.class));
    }

    private MybatisTestSupport.Context context() {
        try {
            Path database = Files.createTempFile(tempDir, "ud-user-mapping", ".db");
            return MybatisTestSupport.mysql(UdUserMapper.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
