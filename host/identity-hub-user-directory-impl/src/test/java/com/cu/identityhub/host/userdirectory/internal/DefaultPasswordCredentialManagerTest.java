package com.cu.identityhub.host.userdirectory.internal;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.host.userdirectory.PasswordVerificationResult;
import com.cu.identityhub.host.userdirectory.UpdateUserPolicyCommand;
import com.cu.identityhub.host.userdirectory.UserDirectoryException;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdSettingMapper;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserCredentialMapper;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserMapper;
import com.cu.identityhub.host.userdirectory.internal.repository.MybatisPasswordCredentialRepository;
import com.cu.identityhub.host.userdirectory.internal.repository.MybatisUdSettingRepository;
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

    private static final SnowflakeIdGenerator ID_GENERATOR = new SnowflakeIdGenerator(1, 1);
    private static final IdentifierGenerator IDENTIFIER_GENERATOR = entity -> ID_GENERATOR.nextId();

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

    @Test
    void weakPasswordRejectedAndExistingPasswordUnchanged() {
        MybatisTestSupport.Context context = context();
        JdbcClient jdbcClient = context.jdbcClient();
        long userId = insertUser(jdbcClient, "E0010", "weak-reject");
        DefaultPasswordCredentialManager manager = manager(
                context, PasswordEncoderFactories.createDelegatingPasswordEncoder());
        manager.setPassword(userId, "goodpass1");

        policyService(context).updatePolicy(
                new UpdateUserPolicyCommand("^(?=.*[A-Za-z])(?=.*\\d).{8,}$", 0, 0, 0, 0));

        assertThatThrownBy(() -> manager.setPassword(userId, "weakweak"))
                .isInstanceOf(UserDirectoryException.class)
                .hasMessageContaining("PASSWORD_POLICY_VIOLATION");
        assertThat(manager.verifyPassword(userId, "goodpass1"))
                .isEqualTo(PasswordVerificationResult.MATCHED);
    }

    @Test
    void setPasswordComputesExpiryOnlyWhenValidityEnabled() {
        MybatisTestSupport.Context context = context();
        JdbcClient jdbcClient = context.jdbcClient();
        long userId = insertUser(jdbcClient, "E0011", "expiry-compute");
        DefaultPasswordCredentialManager manager = manager(
                context, PasswordEncoderFactories.createDelegatingPasswordEncoder());
        MybatisPasswordCredentialRepository store = store(context);

        policyService(context).updatePolicy(new UpdateUserPolicyCommand(".{6,}", 90, 0, 0, 0));
        long before = System.currentTimeMillis() / 1000;
        manager.setPassword(userId, "goodpass1");
        long after = System.currentTimeMillis() / 1000;
        Long expiredTime = store.findByUserId(userId).orElseThrow().getPasswordExpiredTime();
        assertThat(expiredTime).isBetween(before + 90L * 86400 - 5, after + 90L * 86400 + 5);

        policyService(context).updatePolicy(new UpdateUserPolicyCommand(".{6,}", 0, 0, 0, 0));
        manager.setPassword(userId, "newpass12");
        assertThat(store.findByUserId(userId).orElseThrow().getPasswordExpiredTime()).isNull();
    }

    @Test
    void expiredPasswordReturnsExpiredOnlyWhenPasswordMatches() {
        MybatisTestSupport.Context context = context();
        JdbcClient jdbcClient = context.jdbcClient();
        long userId = insertUser(jdbcClient, "E0012", "expired-check");
        DefaultPasswordCredentialManager manager = manager(
                context, PasswordEncoderFactories.createDelegatingPasswordEncoder());
        manager.setPassword(userId, "goodpass1");
        jdbcClient.sql("UPDATE ud_user_credential SET password_expired_time = :past WHERE user_id = :userId")
                .param("past", System.currentTimeMillis() / 1000 - 10)
                .param("userId", userId)
                .update();

        assertThat(manager.verifyPassword(userId, "goodpass1"))
                .isEqualTo(PasswordVerificationResult.PASSWORD_EXPIRED);
        assertThat(manager.verifyPassword(userId, "wrongpass"))
                .isEqualTo(PasswordVerificationResult.MISMATCHED);
    }

    private DefaultPasswordCredentialManager manager(MybatisTestSupport.Context context,
                                                     PasswordEncoder encoder) {
        return new DefaultPasswordCredentialManager(store(context), encoder, policyService(context));
    }

    private DefaultUserPolicyService policyService(MybatisTestSupport.Context context) {
        return new DefaultUserPolicyService(
                new MybatisUdSettingRepository(context.mapper(UdSettingMapper.class), IDENTIFIER_GENERATOR),
                context.transactionManager());
    }

    private MybatisPasswordCredentialRepository store(MybatisTestSupport.Context context) {
        return new MybatisPasswordCredentialRepository(
                context.mapper(UdUserCredentialMapper.class),
                context.mapper(UdUserMapper.class), ID_GENERATOR);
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
            return MybatisTestSupport.mysql(UdUserMapper.class, UdUserCredentialMapper.class, UdSettingMapper.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
