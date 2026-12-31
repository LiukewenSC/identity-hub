package com.cu.identityhub.host.userdirectory.internal;

import com.cu.identityhub.cache.CacheKeyFactory;
import com.cu.identityhub.cache.internal.InMemoryCache;
import com.cu.identityhub.host.permission.RoleService;
import com.cu.identityhub.host.userdirectory.PasswordCredential;
import com.cu.identityhub.host.userdirectory.UserPolicy;
import com.cu.identityhub.host.userdirectory.internal.repository.PasswordCredentialRepository;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证登录失败窗口计数、达阈锁定、最后持有者守卫、解锁与缓存丢失不解锁语义。
 *
 * @author kewen
 * @since 2026-12-12
 */
class DefaultLoginFailureServiceTest {

    /** 策略中有效期段不参与本组测试，置 0 关闭。 */
    private static final UserPolicy LOCK_POLICY = new UserPolicy(".{6,}", 0, 10, 5, 30);

    @Test
    void locksWhenFailuresReachThresholdWithinWindow() {
        InMemoryCredentialRepository repository = new InMemoryCredentialRepository();
        repository.upsertEnabled(1L, true);
        DefaultLoginFailureService service = service(repository, LOCK_POLICY, false);

        for (int i = 0; i < 4; i++) {
            service.recordFailure(1L);
        }
        assertThat(service.isTemporarilyLocked(1L)).isFalse();

        long before = System.currentTimeMillis() / 1000;
        service.recordFailure(1L);

        assertThat(service.isTemporarilyLocked(1L)).isTrue();
        assertThat(repository.deadlineOf(1L)).isBetween(before + 30L * 60 - 5, before + 30L * 60 + 60);
    }

    @Test
    void clearFailuresResetsWindowCount() {
        InMemoryCredentialRepository repository = new InMemoryCredentialRepository();
        repository.upsertEnabled(2L, true);
        DefaultLoginFailureService service = service(repository, LOCK_POLICY, false);

        for (int i = 0; i < 4; i++) {
            service.recordFailure(2L);
        }
        service.clearFailures(2L);
        for (int i = 0; i < 4; i++) {
            service.recordFailure(2L);
        }

        assertThat(service.isTemporarilyLocked(2L)).isFalse();
    }

    @Test
    void lastPlatformAdminHolderIsNotAutoLocked() {
        InMemoryCredentialRepository repository = new InMemoryCredentialRepository();
        repository.upsertEnabled(3L, true);
        DefaultLoginFailureService service = service(repository, LOCK_POLICY, true);

        for (int i = 0; i < 5; i++) {
            service.recordFailure(3L);
        }

        assertThat(service.isTemporarilyLocked(3L)).isFalse();
        assertThat(repository.deadlineOf(3L)).isNull();
    }

    @Test
    void failuresDuringLockDoNotExtendDeadline() {
        InMemoryCredentialRepository repository = new InMemoryCredentialRepository();
        repository.upsertEnabled(4L, true);
        DefaultLoginFailureService service = service(repository, LOCK_POLICY, false);
        for (int i = 0; i < 5; i++) {
            service.recordFailure(4L);
        }
        Long deadline = repository.deadlineOf(4L);

        for (int i = 0; i < 5; i++) {
            service.recordFailure(4L);
        }

        assertThat(service.isTemporarilyLocked(4L)).isTrue();
        assertThat(repository.deadlineOf(4L)).isEqualTo(deadline);
    }

    @Test
    void unlockClearsDeadlineAndCounter() {
        InMemoryCredentialRepository repository = new InMemoryCredentialRepository();
        repository.upsertEnabled(5L, true);
        DefaultLoginFailureService service = service(repository, LOCK_POLICY, false);
        for (int i = 0; i < 5; i++) {
            service.recordFailure(5L);
        }

        service.unlock(5L);

        assertThat(service.isTemporarilyLocked(5L)).isFalse();
        assertThat(repository.deadlineOf(5L)).isNull();
    }

    @Test
    void disabledThresholdNeverLocks() {
        InMemoryCredentialRepository repository = new InMemoryCredentialRepository();
        repository.upsertEnabled(6L, true);
        DefaultLoginFailureService service = service(repository,
                new UserPolicy(".{6,}", 0, 10, 0, 30), false);

        for (int i = 0; i < 10; i++) {
            service.recordFailure(6L);
        }

        assertThat(service.isTemporarilyLocked(6L)).isFalse();
    }

    @Test
    void cacheLossDoesNotClearPersistedDeadline() {
        InMemoryCredentialRepository repository = new InMemoryCredentialRepository();
        repository.upsertEnabled(7L, true);
        DefaultLoginFailureService first = service(repository, LOCK_POLICY, false);
        for (int i = 0; i < 5; i++) {
            first.recordFailure(7L);
        }
        assertThat(first.isTemporarilyLocked(7L)).isTrue();

        // 新服务实例使用全新计数缓存，截止时间在仓储中已落库，不应被判为解锁。
        DefaultLoginFailureService restarted = service(repository, LOCK_POLICY, false);
        assertThat(restarted.isTemporarilyLocked(7L)).isTrue();
    }

    private DefaultLoginFailureService service(InMemoryCredentialRepository repository,
                                               UserPolicy policy, boolean lastHolder) {
        com.cu.identityhub.host.userdirectory.UserPolicyService policyService =
                mock(com.cu.identityhub.host.userdirectory.UserPolicyService.class);
        when(policyService.getPolicy()).thenReturn(policy);
        RoleService roleService = mock(RoleService.class);
        when(roleService.isLastPlatformAdminHolder(org.mockito.ArgumentMatchers.anyLong()))
                .thenReturn(lastHolder);
        InMemoryCache cache = new InMemoryCache(new ObjectMapper(), 10_000);
        return new DefaultLoginFailureService(repository, policyService, roleService,
                new CacheKeyFactory("ih").scoped(cache, "user-directory", "login-failure", "0", "v1"));
    }

    /** 内存凭据仓储替身：只模拟本组测试需要的存取语义。 */
    private static final class InMemoryCredentialRepository implements PasswordCredentialRepository {

        /** 用户 ID 到凭据可变状态的映射。 */
        private final Map<Long, MutableCredential> credentials = new HashMap<>();

        @Override
        public Optional<PasswordCredential> findByUserId(long userId) {
            MutableCredential credential = credentials.get(userId);
            if (credential == null) {
                return Optional.empty();
            }
            return Optional.of(new PasswordCredential(userId, credential.passwordHash, credential.enabled,
                    credential.passwordExpiredTime, credential.accountLockedDeadline));
        }

        @Override
        public boolean userExists(long userId) {
            return credentials.containsKey(userId);
        }

        @Override
        public void upsertPassword(long userId, String passwordHash, Long passwordExpiredTime) {
            MutableCredential credential = credentials.computeIfAbsent(userId, id -> new MutableCredential());
            credential.passwordHash = passwordHash;
            credential.passwordExpiredTime = passwordExpiredTime;
            credential.enabled = true;
        }

        @Override
        public void upsertEnabled(long userId, boolean enabled) {
            MutableCredential credential = credentials.computeIfAbsent(userId, id -> new MutableCredential());
            credential.enabled = enabled;
        }

        @Override
        public void updateAccountLockedDeadline(long userId, Long accountLockedDeadline) {
            MutableCredential credential = credentials.get(userId);
            if (credential != null) {
                credential.accountLockedDeadline = accountLockedDeadline;
            }
        }

        private Long deadlineOf(long userId) {
            MutableCredential credential = credentials.get(userId);
            return credential == null ? null : credential.accountLockedDeadline;
        }

        /** 可变凭据状态替身。 */
        private static final class MutableCredential {

            /** 密码哈希（本组测试不使用）。 */
            private String passwordHash;

            /** 凭据是否启用。 */
            private boolean enabled = true;

            /** 密码过期时间（epoch 秒）。 */
            private Long passwordExpiredTime;

            /** 账号锁定截止时间（epoch 秒）。 */
            private Long accountLockedDeadline;
        }
    }
}
