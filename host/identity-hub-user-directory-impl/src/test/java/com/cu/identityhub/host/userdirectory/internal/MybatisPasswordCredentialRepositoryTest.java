package com.cu.identityhub.host.userdirectory.internal;

import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.host.userdirectory.PasswordCredential;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserCredentialMapper;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserMapper;
import com.cu.identityhub.host.userdirectory.internal.repository.MybatisPasswordCredentialRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证密码凭据仓储只返回用户 ID、密码哈希和启用状态。
 *
 * @author kewen
 * @since 2026-12-09
 */
class MybatisPasswordCredentialRepositoryTest {

    private static final SnowflakeIdGenerator ID_GENERATOR = new SnowflakeIdGenerator(1, 1);

    @TempDir
    Path tempDir;

    @Test
    void readsCredentialByUserId() {
        MybatisTestSupport.Context context = context();
        JdbcClient jdbcClient = context.jdbcClient();
        jdbcClient.sql("""
                INSERT INTO ud_user (id, employee_no, username, create_time, update_time)
                VALUES (1, 'E0001', 'admin', 1, 1)
                """).update();
        long userId = jdbcClient.sql("SELECT id FROM ud_user WHERE employee_no = 'E0001'")
                .query(Long.class).single();
        jdbcClient.sql("""
                INSERT INTO ud_user_credential (id, user_id, password, enabled, create_time, update_time)
                VALUES (1, :userId, '{bcrypt}hash', 1, 1, 1)
                """).param("userId", userId).update();

        MybatisPasswordCredentialRepository repository = repository(context);

        PasswordCredential credential = repository.findByUserId(userId).orElseThrow();
        assertThat(credential.getUserId()).isEqualTo(userId);
        assertThat(credential.getPasswordHash()).isEqualTo("{bcrypt}hash");
        assertThat(credential.isEnabled()).isTrue();
        assertThat(repository.findByUserId(999L)).isEmpty();
        assertThat(repository.userExists(userId)).isTrue();
        assertThat(repository.userExists(999L)).isFalse();
    }

    @Test
    void returnsEmptyPasswordWhenCredentialHasNoPassword() {
        MybatisTestSupport.Context context = context();
        JdbcClient jdbcClient = context.jdbcClient();
        jdbcClient.sql("""
                INSERT INTO ud_user (id, employee_no, username, create_time, update_time)
                VALUES (1, 'E0002', 'user1', 1, 1)
                """).update();
        long userId = jdbcClient.sql("SELECT id FROM ud_user WHERE employee_no = 'E0002'")
                .query(Long.class).single();
        jdbcClient.sql("""
                INSERT INTO ud_user_credential (id, user_id, password, enabled, create_time, update_time)
                VALUES (2, :userId, NULL, 0, 1, 1)
                """).param("userId", userId).update();

        PasswordCredential credential = repository(context).findByUserId(userId).orElseThrow();
        assertThat(credential.getPasswordHash()).isNull();
        assertThat(credential.isEnabled()).isFalse();
    }

    private MybatisPasswordCredentialRepository repository(MybatisTestSupport.Context context) {
        return new MybatisPasswordCredentialRepository(
                context.mapper(UdUserCredentialMapper.class),
                context.mapper(UdUserMapper.class), ID_GENERATOR);
    }

    private MybatisTestSupport.Context context() {
        try {
            Path database = Files.createTempFile(tempDir, "ud-credential-store", ".db");
            return MybatisTestSupport.mysql(UdUserMapper.class, UdUserCredentialMapper.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
