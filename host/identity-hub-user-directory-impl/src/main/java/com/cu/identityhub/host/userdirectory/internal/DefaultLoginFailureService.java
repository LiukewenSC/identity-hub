package com.cu.identityhub.host.userdirectory.internal;

import com.cu.identityhub.cache.PrefixedCache;
import com.cu.identityhub.host.permission.RoleService;
import com.cu.identityhub.host.userdirectory.LoginFailureService;
import com.cu.identityhub.host.userdirectory.PasswordCredential;
import com.cu.identityhub.host.userdirectory.UserPolicy;
import com.cu.identityhub.host.userdirectory.UserPolicyService;
import com.cu.identityhub.host.userdirectory.internal.repository.PasswordCredentialRepository;

import java.time.Instant;
import java.util.Optional;

/**
 * 登录失败计数与自动锁定默认实现：窗口内失败计数存缓存，
 * 达阈值写账号锁定截止时间；最后管理员持有者跳过自动锁定。
 *
 * @author kewen
 * @since 2026-12-12
 */
public final class DefaultLoginFailureService implements LoginFailureService {

    /** 一分钟的秒数，用于窗口与锁定时长换算。 */
    private static final long SECONDS_PER_MINUTE = 60L;

    /** 密码凭据仓储，提供截止时间读写。 */
    private final PasswordCredentialRepository credentialRepository;

    /** 用户策略服务，提供窗口/阈值/锁定时长。 */
    private final UserPolicyService userPolicyService;

    /** 角色服务，用于最后一个平台管理员持有者守卫；裁剪装配下可空（视为非守卫）。 */
    private final RoleService roleService;

    /** 失败计数缓存视图（按用户数字 ID 为键）；未装配缓存时可空，计数整体停用但截止时间判定仍可用。 */
    private final PrefixedCache failureCache;

    /**
     * 构造登录失败服务。
     *
     * @param credentialRepository 密码凭据仓储
     * @param userPolicyService    用户策略服务
     * @param roleService          角色服务（守卫查询），可空
     * @param failureCache         失败计数缓存视图，可空
     */
    public DefaultLoginFailureService(PasswordCredentialRepository credentialRepository,
                                      UserPolicyService userPolicyService,
                                      RoleService roleService,
                                      PrefixedCache failureCache) {
        this.credentialRepository = credentialRepository;
        this.userPolicyService = userPolicyService;
        this.roleService = roleService;
        this.failureCache = failureCache;
    }

    @Override
    public boolean recordFailure(long userId) {
        UserPolicy policy = userPolicyService.getPolicy();
        if (policy.lockMaxFailures() <= 0 || policy.lockWindowMinutes() <= 0
                || policy.lockDurationMinutes() <= 0) {
            return false;
        }
        if (failureCache == null) {
            // 未装配缓存时计数无处安放：停用计数，锁定判定仍可由截止时间回答。
            return false;
        }
        // 已锁定期内继续失败不得累计或延长截止时间，否则攻击者可无限续锁合法用户。
        if (isTemporarilyLocked(userId)) {
            return false;
        }
        Instant now = Instant.now();
        long count = failureCache.increment(String.valueOf(userId), 1,
                now.plusSeconds(policy.lockWindowMinutes() * SECONDS_PER_MINUTE));
        if (count < policy.lockMaxFailures()) {
            return false;
        }
        failureCache.delete(String.valueOf(userId));
        // 最后持有者守卫：自动锁定路径必须与管理员手动锁定同守卫，避免唯一管理员被锁死。
        if (roleService != null && roleService.isLastPlatformAdminHolder(userId)) {
            return false;
        }
        ensureCredentialRow(userId);
        credentialRepository.updateAccountLockedDeadline(userId,
                now.plusSeconds(policy.lockDurationMinutes() * SECONDS_PER_MINUTE).getEpochSecond());
        return true;
    }

    @Override
    public void clearFailures(long userId) {
        if (failureCache != null) {
            failureCache.delete(String.valueOf(userId));
        }
    }

    @Override
    public boolean isTemporarilyLocked(long userId) {
        return credentialRepository.findByUserId(userId)
                .map(PasswordCredential::getAccountLockedDeadline)
                .filter(deadline -> deadline > Instant.now().getEpochSecond())
                .isPresent();
    }

    @Override
    public void unlock(long userId) {
        credentialRepository.updateAccountLockedDeadline(userId, null);
        clearFailures(userId);
    }

    /** 无凭据行的外部认证用户也要能落锁定截止时间，先建空凭据行再写截止时间。 */
    private void ensureCredentialRow(long userId) {
        Optional<PasswordCredential> existing = credentialRepository.findByUserId(userId);
        if (existing.isEmpty()) {
            credentialRepository.upsertEnabled(userId, true);
        }
    }
}
