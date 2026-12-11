package com.cu.identityhub.host.userdirectory.internal;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserCredentialMapper;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserMapper;
import com.cu.identityhub.host.userdirectory.internal.repository.MybatisPasswordCredentialRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证密码凭据写入、启用状态切换和用户存在性校验。
 *
 * @author kewen
 * @since 2026-12-08
 */
class DefaultPasswordCredentialManagerTest {

    @TempDir
    Path tempDir;

    @Test
    void hashesPasswordAndKeepsCredentialEnabledState() {
        MybatisTestSupport.Context context = context();
        JdbcClient jdbcClient = context.jdbcClient();
        long userId = insertUser(jdbcClient, "E0001", "admin");

        PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        DefaultPasswordCredentialManager manager = manager(context, encoder);

        manager.setPassword(userId, "admin123");
        MybatisPasswordCredentialRepository store = store(context);
        assertThat(encoder.matches("admin123", store.findByUserId(userId).orElseThrow().getPasswordHash()))
                .isTrue();
        assertThat(store.findByUserId(userId).orElseThrow().isEnabled()).isTrue();

        manager.setEnabled(userId, false);
        assertThat(store.findByUserId(userId).orElseThrow().isEnabled()).isFalse();

        manager.setPassword(userId, "new-password");
        assertThat(store.findByUserId(userId).orElseThrow().isEnabled()).isFalse();
        assertThat(encoder.matches("new-password", store.findByUserId(userId).orElseThrow().getPasswordHash()))
                .isTrue();
    }

    @Test
    void createsCredentialRowWhenTogglingEnabled() {
        MybatisTestSupport.Context context = context();
        JdbcClient jdbcClient = context.jdbcClient();
        long userId = insertUser(jdbcClient, "E0002", "user1");

        DefaultPasswordCredentialManager manager = manager(
                context, PasswordEncoderFactories.createDelegatingPasswordEncoder());
        manager.setEnabled(userId, true);

        MybatisPasswordCredentialRepository store = store(context);
        assertThat(store.findByUserId(userId)).isPresent();
        assertThat(store.findByUserId(userId).orElseThrow().getPasswordHash()).isNull();
        assertThat(store.findByUserId(userId).orElseThrow().isEnabled()).isTrue();
    }

    @Test
    void rejectsMissingUserAndBlankPassword() {
        MybatisTestSupport.Context context = context();
        DefaultPasswordCredentialManager manager = manager(
                context, PasswordEncoderFactories.createDelegatingPasswordEncoder());

        assertThatThrownBy(() -> manager.setPassword(999L, "secret"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("user not found");

        JdbcClient jdbcClient = context.jdbcClient();
        long userId = insertUser(jdbcClient, "E0003", "blank-password");
        assertThatThrownBy(() -> manager.setPassword(userId, "  "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("password must not be blank");
    }

    private DefaultPasswordCredentialManager manager(MybatisTestSupport.Context context,
                                                     PasswordEncoder encoder) {
        return new DefaultPasswordCredentialManager(store(context), encoder);
    }

    private MybatisPasswordCredentialRepository store(MybatisTestSupport.Context context) {
        return new MybatisPasswordCredentialRepository(
                context.mapper(UdUserCredentialMapper.class),
                context.mapper(UdUserMapper.class));
    }

    private long insertUser(JdbcClient jdbcClient, String employeeNo, String username) {
        jdbcClient.sql("""
                        INSERT INTO ud_user (id, employee_no, username, create_time, update_time)
                        VALUES (:id, :employeeNo, :username, 1, 1)
                        """)
                .param("id", IdWorker.getId())
                .param("employeeNo", employeeNo)
                .param("username", username)
                .update();
        return jdbcClient.sql("SELECT id FROM ud_user WHERE employee_no = :employeeNo")
                .param("employeeNo", employeeNo)
                .query(Long.class)
                .single();
    }

    private MybatisTestSupport.Context context() {
        try {
            Path database = Files.createTempFile(tempDir, "ud-credential", ".db");
            return MybatisTestSupport.mysql(UdUserMapper.class, UdUserCredentialMapper.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
