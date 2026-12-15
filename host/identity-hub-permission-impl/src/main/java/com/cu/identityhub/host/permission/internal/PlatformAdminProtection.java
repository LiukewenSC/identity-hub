package com.cu.identityhub.host.permission.internal;

import com.cu.identityhub.host.application.domain.SystemApplicationConstant;
import com.cu.identityhub.host.permission.GrantView;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSubject;
import com.cu.identityhub.host.permission.PermissionSubjectCodec;
import com.cu.identityhub.host.permission.PermissionSubjectType;
import com.cu.identityhub.host.permission.PermissionSystemErrors;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.host.permission.RoleView;
import com.cu.identityhub.host.permission.internal.repository.AuthzRepository;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 内置系统管理员（platform-admin）保护规则的唯一校验点：角色不可删除/禁用、
 * 持有者不可清空。角色服务与用户管理守卫全部委托本类，避免规则分散。
 *
 * @author kewen
 * @since 2026-12-11
 */
public final class PlatformAdminProtection {

    /** 授权仓储。 */
    private final AuthzRepository repository;

    /** 用户目录（有效持有者判定）。 */
    private final UserDirectory userDirectory;

    public PlatformAdminProtection(AuthzRepository repository, UserDirectory userDirectory) {
        this.repository = repository;
        this.userDirectory = userDirectory;
    }

    /**
     * 判断角色是否为受保护的内置系统管理员角色。
     *
     * @param system 角色所属权限系统
     * @param role   目标角色
     * @return 内置系统的 platform-admin 返回 true
     */
    public boolean isProtectedRole(PermissionSystemView system, RoleView role) {
        return system.builtin() && SystemApplicationConstant.PLATFORM_ADMIN_ROLE_CODE.equals(role.code());
    }

    /**
     * 断言角色可被禁用：受保护角色的禁用操作拒绝（启用操作不受影响）。
     *
     * @param system  角色所属权限系统
     * @param role    目标角色
     * @param enabled 目标启用状态
     * @throws PermissionException 禁用受保护角色时抛出
     */
    public void assertCanDisable(PermissionSystemView system, RoleView role, boolean enabled) {
        if (!enabled && isProtectedRole(system, role)) {
            throw new PermissionException(PermissionSystemErrors.BUILTIN_ADMIN_ROLE_PROTECTED,
                    "roleId", "roleId: BUILTIN_ADMIN_PROTECTED");
        }
    }

    /**
     * 断言角色可被删除：受保护角色拒绝删除。
     *
     * @param system 角色所属权限系统
     * @param role   目标角色
     * @throws PermissionException 删除受保护角色时抛出
     */
    public void assertCanDelete(PermissionSystemView system, RoleView role) {
        if (isProtectedRole(system, role)) {
            throw new PermissionException(PermissionSystemErrors.BUILTIN_ADMIN_ROLE_PROTECTED,
                    "roleId", "roleId: BUILTIN_ADMIN_PROTECTED");
        }
    }

    /**
     * 断言用户角色替换不会清空最后一个有效持有者。
     *
     * <p>先锁角色行再以当前读计数，并发移除不同持有者被串行化，后到者必然看到更新后计数。</p>
     *
     * @param system          目标权限系统
     * @param userId          正在替换角色的用户
     * @param newRoleIds      替换后的角色集合
     * @throws PermissionException 将移除最后一个有效持有者时抛出
     */
    public void assertNotRemovingLastHolder(PermissionSystemView system, long userId, List<Long> newRoleIds) {
        if (!system.builtin()) {
            return;
        }
        Optional<RoleView> adminRole = repository.findRoleByCode(system.id(), SystemApplicationConstant.PLATFORM_ADMIN_ROLE_CODE);
        if (adminRole.isEmpty()) {
            return;
        }
        long adminRoleId = adminRole.get().id();
        boolean currentlyHolds = repository.listUserRoles(system.id(), userId).stream()
                .anyMatch(role -> role.id() == adminRoleId);
        if (!currentlyHolds || newRoleIds.contains(adminRoleId)) {
            return;
        }
        repository.lockRoleRow(adminRoleId);
        List<Long> holderIds = repository.listUserIdsByRoleForUpdate(system.id(), adminRoleId);
        if (validHolderIds(holderIds, userId).isEmpty()) {
            throw new PermissionException(PermissionSystemErrors.LAST_PLATFORM_ADMIN_PROTECTED,
                    "userId", "userId: LAST_HOLDER_PROTECTED");
        }
    }

    /**
     * 判断授权行是否为受保护的平台管理员种子通配授权行（内置系统内主体为 platform-admin 且操作为 `*`）。
     *
     * @param system 授权行所属权限系统
     * @param grant  目标授权行
     * @return 受保护种子授权时返回 true
     */
    public boolean isProtectedGrant(PermissionSystemView system, GrantView grant) {
        if (!system.builtin() || !"*".equals(grant.operationCode())) {
            return false;
        }
        String expectedSubject = PermissionSubjectCodec.format(new PermissionSubject(
                system.code(), PermissionSubjectType.ROLE,
                List.of(SystemApplicationConstant.PLATFORM_ADMIN_ROLE_CODE)));
        return expectedSubject.equals(grant.subject());
    }

    /**
     * 断言授权行可被删除：受保护种子授权拒绝删除，防止把系统管理员自己锁在门外。
     *
     * @param system 授权行所属权限系统
     * @param grant  目标授权行
     * @throws PermissionException 删除受保护种子授权时抛出
     */
    public void assertGrantDeletable(PermissionSystemView system, GrantView grant) {
        if (isProtectedGrant(system, grant)) {
            throw new PermissionException(PermissionSystemErrors.PLATFORM_ADMIN_GRANT_PROTECTED,
                    "grantId", "grantId: PLATFORM_ADMIN_GRANT_PROTECTED");
        }
    }

    /**
     * 断言角色的授权集合可被批量替换：受保护角色拒绝整表替换（会连带清空其种子通配授权）。
     *
     * @param system 角色所属权限系统
     * @param role   目标角色
     * @throws PermissionException 替换受保护角色授权时抛出
     */
    public void assertRoleGrantsReplaceable(PermissionSystemView system, RoleView role) {
        if (isProtectedRole(system, role)) {
            throw new PermissionException(PermissionSystemErrors.PLATFORM_ADMIN_GRANT_PROTECTED,
                    "roleId", "roleId: PLATFORM_ADMIN_GRANT_PROTECTED");
        }
    }

    /**
     * 判断用户是否为最后一个有效持有者（归档/锁定/禁用前的守卫入口）。
     *
     * @param userId 用户 ID
     * @return 是最后一个有效持有者返回 true
     */
    public boolean isLastHolder(long userId) {
        Optional<PermissionSystemView> builtin = repository.findBuiltinPermissionSystem();
        if (builtin.isEmpty()) {
            return false;
        }
        Optional<RoleView> adminRole = repository.findRoleByCode(builtin.get().id(), SystemApplicationConstant.PLATFORM_ADMIN_ROLE_CODE);
        if (adminRole.isEmpty() || !adminRole.get().enabled()) {
            return false;
        }
        List<Long> validHolders = validHolderIds(
                repository.listUserIdsByRole(builtin.get().id(), adminRole.get().id()), null);
        return validHolders.size() == 1 && validHolders.contains(userId);
    }

    /** 有效持有者 = 存在、已启用、未锁定、未归档的用户（excludeUserId 为正在被移除者时排除）。 */
    private List<Long> validHolderIds(List<Long> holderIds, Long excludeUserId) {
        List<Long> valid = new ArrayList<>();
        for (Long holderId : holderIds) {
            if (excludeUserId != null && holderId.equals(excludeUserId)) {
                continue;
            }
            Optional<UserView> user = userDirectory.findById(holderId);
            if (user.isPresent() && user.get().isEnabled() && !user.get().isLocked() && !user.get().isArchived()) {
                valid.add(holderId);
            }
        }
        return valid;
    }
}
