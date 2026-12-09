package com.cu.sso.server.admin.user;

import com.cu.sso.server.admin.user.dto.CreateUserRequest;
import com.cu.sso.server.admin.user.dto.UpdateUserRequest;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.exception.CommonErrors;
import com.cu.sso.server.store.LoginSessionStore;
import com.cu.sso.user.directory.CreateUserCommand;
import com.cu.sso.user.directory.UpdateUserCommand;
import com.cu.sso.user.directory.UserDetail;
import com.cu.sso.user.directory.UserManagement;
import com.cu.sso.user.directory.UserPage;
import com.cu.sso.user.directory.UserQuery;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 用户管理服务：把管理端请求转换为 user-directory 命令，并在状态变更时删除登录会话。
 * user-directory 异常直接上抛，由 GlobalExceptionHandler 统一转换。
 *
 * @author kewen
 * @since 2026-12-08
 */
@Service
public class UserAdminService {

    private final UserManagement userManagement;

    private final LoginSessionStore loginSessionStore;

    public UserAdminService(UserManagement userManagement, LoginSessionStore loginSessionStore) {
        this.userManagement = userManagement;
        this.loginSessionStore = loginSessionStore;
    }

    /** 分页查询用户。 */
    public UserPage list(UserQuery query) {
        return userManagement.listUsers(query);
    }

    /** 查询用户详情。 */
    public UserDetail get(long id) {
        return userManagement.getUser(id);
    }

    /**
     * 创建用户。
     *
     * @throws BusinessException 主部门缺失时抛出
     */
    public UserDetail create(CreateUserRequest request) {
        if (request == null || request.primaryDeptId() == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "primaryDeptId: REQUIRED");
        }
        return userManagement.createUser(new CreateUserCommand(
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
                request.partTimeDeptIds()));
    }

    /**
     * 修改用户资料和部门关系。
     *
     * @throws BusinessException 主部门缺失时抛出
     */
    public UserDetail update(long id, UpdateUserRequest request) {
        if (request == null || request.primaryDeptId() == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "primaryDeptId: REQUIRED");
        }
        return userManagement.updateUser(id, new UpdateUserCommand(
                request.username(),
                request.name(),
                request.nickName(),
                request.email(),
                request.phone(),
                request.gender(),
                request.primaryDeptId(),
                request.partTimeDeptIds()));
    }

    /** 切换启用状态；禁用前先写入用户级撤销时间戳，避免旧会话继续可用。 */
    @Transactional
    public UserDetail setEnabled(long id, Boolean enabled) {
        requireFlag(enabled, "enabled");
        if (!enabled) {
            loginSessionStore.revokeAllForUser(id);
        }
        return userManagement.setEnabled(id, enabled);
    }

    /** 切换锁定状态；锁定前先写入用户级撤销时间戳，避免旧会话继续可用。 */
    @Transactional
    public UserDetail setLocked(long id, Boolean locked) {
        requireFlag(locked, "locked");
        if (locked) {
            loginSessionStore.revokeAllForUser(id);
        }
        return userManagement.setLocked(id, locked);
    }

    /** 归档或恢复用户；归档前先写入用户级撤销时间戳，避免旧会话继续可用。 */
    @Transactional
    public UserDetail setArchived(long id, Boolean archived) {
        requireFlag(archived, "archived");
        if (archived) {
            loginSessionStore.revokeAllForUser(id);
        }
        return userManagement.setArchived(id, archived);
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

    /** 切换密码凭据启用状态。 */
    public void setCredentialEnabled(long id, Boolean enabled) {
        requireFlag(enabled, "enabled");
        userManagement.setCredentialEnabled(id, enabled);
    }

    private void requireFlag(Boolean value, String field) {
        if (value == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, field + ": REQUIRED");
        }
    }
}
