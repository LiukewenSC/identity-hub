package com.cu.identityhub.admin.user;

import com.cu.identityhub.admin.user.dto.CreateUserReq;
import com.cu.identityhub.admin.user.dto.DepartmentAssignmentResp;
import com.cu.identityhub.admin.user.dto.UpdateUserReq;
import com.cu.identityhub.admin.user.dto.UserDetailResp;
import com.cu.identityhub.admin.user.dto.UserPageResp;
import com.cu.identityhub.admin.user.dto.UserSummaryResp;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSystemErrors;
import com.cu.identityhub.host.permission.RoleService;
import com.cu.identityhub.kernel.login.store.LoginSessionStore;
import com.cu.identityhub.host.userdirectory.CreateUserCommand;
import com.cu.identityhub.host.userdirectory.LoginFailureService;
import com.cu.identityhub.host.userdirectory.DepartmentAssignment;
import com.cu.identityhub.host.userdirectory.UpdateUserCommand;
import com.cu.identityhub.host.userdirectory.UserDetail;
import com.cu.identityhub.host.userdirectory.UserManagement;
import com.cu.identityhub.host.userdirectory.UserPage;
import com.cu.identityhub.host.userdirectory.UserQuery;
import com.cu.identityhub.host.userdirectory.UserSummary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 用户管理服务：把管理端请求转换为 user-directory 命令，并在状态变更时删除登录会话；
 * 库读模型在此映射为宿主 Resp，线格式归宿主所有。
 * user-directory 异常直接上抛，由 GlobalExceptionHandler 统一转换。
 *
 * @author kewen
 * @since 2026-12-08
 */
@Service
public class UserAdminService {

    private final UserManagement userManagement;

    private final LoginSessionStore loginSessionStore;

    /** 角色服务：最后一个内置系统管理员持有者守卫（归档/锁定/禁用前校验）。 */
    private final RoleService roleService;

    /** 登录失败服务：自动锁定解除入口（清截止时间与计数）。 */
    private final LoginFailureService loginFailureService;

    public UserAdminService(UserManagement userManagement, LoginSessionStore loginSessionStore, RoleService roleService,
                            LoginFailureService loginFailureService) {
        this.userManagement = userManagement;
        this.loginSessionStore = loginSessionStore;
        this.roleService = roleService;
        this.loginFailureService = loginFailureService;
    }

    /** 分页查询用户。 */
    public UserPageResp list(UserQuery query) {
        return toPageResp(userManagement.listUsers(query));
    }

    /** 查询用户详情。 */
    public UserDetailResp get(long id) {
        return toDetailResp(userManagement.getUser(id));
    }

    /**
     * 创建用户。
     *
     * @throws BusinessException 主部门缺失时抛出
     */
    public UserDetailResp create(CreateUserReq request) {
        if (request == null || request.primaryDeptId() == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "primaryDeptId: REQUIRED");
        }
        return toDetailResp(userManagement.createUser(new CreateUserCommand(
                request.employeeNo(),
                request.username(),
                request.name(),
                request.nickName(),
                request.email(),
                request.phone(),
                request.gender(),
                request.enabled(),
                request.password(),
                request.primaryDeptId(),
                request.partTimeDeptIds())));
    }

    /**
     * 修改用户资料和部门关系。
     *
     * @throws BusinessException 主部门缺失时抛出
     */
    public UserDetailResp update(long id, UpdateUserReq request) {
        if (request == null || request.primaryDeptId() == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "primaryDeptId: REQUIRED");
        }
        return toDetailResp(userManagement.updateUser(id, new UpdateUserCommand(
                request.username(),
                request.name(),
                request.nickName(),
                request.email(),
                request.phone(),
                request.gender(),
                request.primaryDeptId(),
                request.partTimeDeptIds())));
    }

    /** 切换启用状态；禁用前先写入用户级撤销时间戳，避免旧会话继续可用。 */
    @Transactional
    public UserDetailResp setEnabled(long id, Boolean enabled) {
        requireFlag(enabled, "enabled");
        if (!enabled) {
            requireNotLastPlatformAdmin(id);
            loginSessionStore.revokeAllForUser(id);
        }
        return toDetailResp(userManagement.setEnabled(id, enabled));
    }

    /** 切换锁定状态；锁定前先写入用户级撤销时间戳，避免旧会话继续可用。 */
    @Transactional
    public UserDetailResp setLocked(long id, Boolean locked) {
        requireFlag(locked, "locked");
        if (locked) {
            requireNotLastPlatformAdmin(id);
            loginSessionStore.revokeAllForUser(id);
        }
        return toDetailResp(userManagement.setLocked(id, locked));
    }

    /** 归档或恢复用户；归档前先写入用户级撤销时间戳，避免旧会话继续可用。 */
    @Transactional
    public UserDetailResp setArchived(long id, Boolean archived) {
        requireFlag(archived, "archived");
        if (archived) {
            requireNotLastPlatformAdmin(id);
            loginSessionStore.revokeAllForUser(id);
        }
        return toDetailResp(userManagement.setArchived(id, archived));
    }

    /**
     * 重置密码。
     *
     * @throws BusinessException 密码为空时抛出
     */
    public void resetPassword(long id, String password) {
        if (password == null || password.isBlank()) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "password: REQUIRED");
        }
        userManagement.resetPassword(id, password);
    }

    /** 解除自动锁定（失败锁定策略的锁定截止时间）；不影响管理员锁定与启停状态。 */
    public UserDetailResp unlockAutoLock(long id) {
        loginFailureService.unlock(id);
        return toDetailResp(userManagement.getUser(id));
    }

    /** 切换密码凭据启用状态。 */
    public void setCredentialEnabled(long id, Boolean enabled) {
        requireFlag(enabled, "enabled");
        userManagement.setCredentialEnabled(id, enabled);
    }

    /** 最后持有者守卫：归档/锁定/禁用将使该用户不再是有效持有者，唯一持有者时整单拒绝。 */
    private void requireNotLastPlatformAdmin(long id) {
        if (roleService.isLastPlatformAdminHolder(id)) {
            throw new PermissionException(PermissionSystemErrors.LAST_PLATFORM_ADMIN_PROTECTED,
                    "userId", "userId: LAST_HOLDER_PROTECTED");
        }
    }

    private void requireFlag(Boolean value, String field) {
        if (value == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, field + ": REQUIRED");
        }
    }

    // 库读模型在此转为宿主 Resp：字段一一对应、雪花 ID 注解随 Resp 保留，保证线格式不变。
    private static UserDetailResp toDetailResp(UserDetail detail) {
        List<DepartmentAssignmentResp> departments = detail.departments() == null
                ? List.of()
                : detail.departments().stream().map(UserAdminService::toAssignmentResp).toList();
        return new UserDetailResp(
                detail.id(), detail.employeeNo(), detail.username(), detail.name(), detail.nickName(),
                detail.displayName(), detail.email(), detail.phone(), detail.gender(),
                detail.enabled(), detail.locked(), detail.archived(), departments,
                detail.passwordConfigured(), detail.credentialEnabled(),
                detail.passwordExpiredTime(), detail.accountLockedDeadline(),
                detail.createdAt(), detail.updatedAt());
    }

    private static DepartmentAssignmentResp toAssignmentResp(DepartmentAssignment assignment) {
        return new DepartmentAssignmentResp(
                assignment.deptId(), assignment.deptCode(), assignment.deptName(), assignment.primary());
    }

    private static UserSummaryResp toSummaryResp(UserSummary summary) {
        return new UserSummaryResp(
                summary.id(), summary.employeeNo(), summary.username(), summary.name(), summary.nickName(),
                summary.displayName(), summary.email(), summary.phone(), summary.gender(),
                summary.enabled(), summary.locked(), summary.archived(),
                summary.primaryDeptId(), summary.primaryDeptCode(), summary.primaryDeptName(),
                summary.partTimeDeptCount());
    }

    private static UserPageResp toPageResp(UserPage page) {
        List<UserSummaryResp> items = page.items() == null
                ? List.of()
                : page.items().stream().map(UserAdminService::toSummaryResp).toList();
        return new UserPageResp(items, page.total(), page.page(), page.size());
    }
}
