package com.cu.identityhub.host.userdirectory.internal;

import com.cu.identityhub.host.userdirectory.UpdateUserPolicyCommand;
import com.cu.identityhub.host.userdirectory.UserPolicy;
import com.cu.identityhub.host.userdirectory.internal.repository.UdSettingRepository;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证用户策略默认值、整组校验拒绝不落库与合法更新回读。
 *
 * @author kewen
 * @since 2026-12-12
 */
class DefaultUserPolicyServiceTest {

    @Test
    void missingKeysReturnCodeDefaults() {
        DefaultUserPolicyService service = service(new InMemorySettingRepository());

        UserPolicy policy = service.getPolicy();

        assertThat(policy.passwordRegex()).isEqualTo(".{6,}");
        assertThat(policy.passwordValidityDays()).isZero();
        assertThat(policy.lockWindowMinutes()).isZero();
        assertThat(policy.lockMaxFailures()).isZero();
        assertThat(policy.lockDurationMinutes()).isZero();
    }

    @Test
    void validUpdatePersistsWholeGroup() {
        InMemorySettingRepository repository = new InMemorySettingRepository();
        DefaultUserPolicyService service = service(repository);

        UserPolicy updated = service.updatePolicy(
                new UpdateUserPolicyCommand("^(?=.*[A-Za-z])(?=.*\\d).{8,}$", 90, 10, 5, 30));

        assertThat(updated.passwordRegex()).isEqualTo("^(?=.*[A-Za-z])(?=.*\\d).{8,}$");
        assertThat(updated.passwordValidityDays()).isEqualTo(90);
        assertThat(updated.lockMaxFailures()).isEqualTo(5);
        assertThat(service.getPolicy()).isEqualTo(updated);
    }

    @Test
    void invalidRegexRejectsWithoutPartialWrite() {
        InMemorySettingRepository repository = new InMemorySettingRepository();
        repository.upsertValue("user.password.validityDays", "30");
        DefaultUserPolicyService service = service(repository);

        assertThatThrownBy(() -> service.updatePolicy(
                new UpdateUserPolicyCommand("([", 90, 10, 5, 30)))
                .hasMessageContaining("passwordRegex: INVALID_PATTERN");

        // 校验先于写入：原有键保持不变，其余键未被本次更新触碰。
        assertThat(repository.findValue("user.password.regex")).isEmpty();
        assertThat(repository.findValue("user.password.validityDays")).contains("30");
    }

    @Test
    void outOfRangeValuesRejectWithoutWrite() {
        InMemorySettingRepository repository = new InMemorySettingRepository();
        DefaultUserPolicyService service = service(repository);

        assertThatThrownBy(() -> service.updatePolicy(
                new UpdateUserPolicyCommand(".{6,}", -1, 10, 5, 30)))
                .hasMessageContaining("passwordValidityDays: OUT_OF_RANGE");
        assertThat(repository.findValue("user.password.regex")).isEmpty();
    }

    private DefaultUserPolicyService service(UdSettingRepository repository) {
        PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
        TransactionStatus status = mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(status);
        return new DefaultUserPolicyService(repository, transactionManager);
    }

    /** 内存设置仓储替身：模拟按键存储语义。 */
    private static final class InMemorySettingRepository implements UdSettingRepository {

        /** 键值内存存储。 */
        private final Map<String, String> values = new HashMap<>();

        @Override
        public Optional<String> findValue(String key) {
            return Optional.ofNullable(values.get(key));
        }

        @Override
        public void upsertValue(String key, String value) {
            values.put(key, value);
        }

        @Override
        public void deleteValue(String key) {
            values.remove(key);
        }
    }
}
