package com.cu.sso.server.admin.user;

import com.cu.sso.server.admin.user.dto.CreateUserRequest;
import com.cu.sso.server.admin.user.dto.UpdateUserRequest;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.exception.ErrorCode;
import com.cu.sso.server.repository.LoginSessionRepository;
import com.cu.sso.user.directory.CreateUserCommand;
import com.cu.sso.user.directory.UpdateUserCommand;
import com.cu.sso.user.directory.UserDetail;
import com.cu.sso.user.directory.UserDirectoryException;
import com.cu.sso.user.directory.UserManagement;
import com.cu.sso.user.directory.UserPage;
import com.cu.sso.user.directory.UserQuery;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 用户管理服务：把管理端请求转换为 user-directory 命令，并在状态变更时删除登录会话。
 *
 * @author kewen
 * @since 2026-12-08
 */
@Service
public class UserAdminService {

    private final UserManagement userManagement;

    private final LoginSessionRepository loginSessionRepository;

    public UserAdminService(UserManagement userManagement, LoginSessionRepository loginSessionRepository) {
        this.userManagement = userManagement;
        this.loginSessionRepository = loginSessionRepository;
    }

    /** 分页查询用户。 */
    public UserPage list(UserQuery query) {
        return userManagement.listUsers(query);
    }

    /** 查询用户详情。 */
    public UserDetail get(long id) {
        try {
            return userManagement.getUser(id);
        } catch (UserDirectoryException e) {
            throw map(e, ErrorCode.INVALID_USER_FIELD);
        }
    }

    /**
     * 创建用户。
     *
     * @throws BusinessException 主部门缺失或用户字段冲突时抛出
     */
    public UserDetail create(CreateUserRequest request) {
        if (request == null || request.primaryDeptId() == null) {
            throw new BusinessException(ErrorCode.MISSING_PARAMS, "primaryDeptId: REQUIRED");
        }
        try {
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
        } catch (UserDirectoryException e) {
            throw map(e, ErrorCode.INVALID_USER_FIELD);
        }
    }

    /**
     * 修改用户资料和部门关系。
     *
     * @throws BusinessException 主部门缺失或用户字段冲突时抛出
     */
    public UserDetail update(long id, UpdateUserRequest request) {
        if (request == null || request.primaryDeptId() == null) {
            throw new BusinessException(ErrorCode.MISSING_PARAMS, "primaryDeptId: REQUIRED");
        }
        try {
            return userManagement.updateUser(id, new UpdateUserCommand(
                    request.username(),
                    request.name(),
                    request.nickName(),
                    request.email(),
                    request.phone(),
                    request.gender(),
                    request.primaryDeptId(),
                    request.partTimeDeptIds()));
        } catch (UserDirectoryException e) {
            throw map(e, ErrorCode.INVALID_USER_FIELD);
        }
    }

    /** 切换启用状态；禁用后立即删除该用户的登录会话。 */
    @Transactional
    public UserDetail setEnabled(long id, Boolean enabled) {
        requireFlag(enabled, "enabled");
        UserDetail detail = call(() -> userManagement.setEnabled(id, enabled));
        if (!enabled) {
            loginSessionRepository.deleteByUserId(id);
        }
        return detail;
    }

    /** 切换锁定状态；锁定后立即删除该用户的登录会话。 */
    @Transactional
    public UserDetail setLocked(long id, Boolean locked) {
        requireFlag(locked, "locked");
        UserDetail detail = call(() -> userManagement.setLocked(id, locked));
        if (locked) {
            loginSessionRepository.deleteByUserId(id);
        }
        return detail;
    }

    /** 归档或恢复用户；归档后立即删除该用户的登录会话。 */
    @Transactional
    public UserDetail setArchived(long id, Boolean archived) {
        requireFlag(archived, "archived");
        UserDetail detail = call(() -> userManagement.setArchived(id, archived));
        if (archived) {
            loginSessionRepository.deleteByUserId(id);
        }
        return detail;
    }

    /**
     * 重置密码。
     *
     * @throws BusinessException 密码为空或用户不存在时抛出
     */
    public void resetPassword(long id, String password) {
        if (password == null || password.isBlank()) {
            throw new BusinessException(ErrorCode.MISSING_PARAMS, "password: REQUIRED");
        }
        call(() -> {
            userManagement.resetPassword(id, password);
            return null;
        });
    }

    /** 切换密码凭据启用状态。 */
    public void setCredentialEnabled(long id, Boolean enabled) {
        requireFlag(enabled, "enabled");
        call(() -> {
            userManagement.setCredentialEnabled(id, enabled);
            return null;
        });
    }

    private void requireFlag(Boolean value, String field) {
        if (value == null) {
            throw new BusinessException(ErrorCode.MISSING_PARAMS, field + ": REQUIRED");
        }
    }

    private <T> T call(UserDirectoryCall<T> call) {
        try {
            return call.run();
        } catch (UserDirectoryException e) {
            throw map(e, ErrorCode.INVALID_USER_FIELD);
        }
    }

    private BusinessException map(UserDirectoryException e, ErrorCode invalidFieldCode) {
        ErrorCode code = switch (e.getCode()) {
            case USER_NOT_FOUND -> ErrorCode.USER_NOT_FOUND;
            case USER_ALREADY_EXISTS -> ErrorCode.USER_ALREADY_EXISTS;
            case DEPARTMENT_NOT_FOUND -> ErrorCode.DEPARTMENT_NOT_FOUND;
            case DEPARTMENT_ALREADY_EXISTS -> ErrorCode.DEPARTMENT_ALREADY_EXISTS;
            case DEPARTMENT_HAS_CHILDREN -> ErrorCode.DEPARTMENT_HAS_CHILDREN;
            case DEPARTMENT_HAS_USERS -> ErrorCode.DEPARTMENT_HAS_USERS;
            case INVALID_PRIMARY_DEPARTMENT -> ErrorCode.INVALID_PRIMARY_DEPARTMENT;
            case DUPLICATE_DEPARTMENT_ASSIGNMENT -> ErrorCode.DUPLICATE_DEPARTMENT_ASSIGNMENT;
            case DEPARTMENT_CYCLE -> ErrorCode.DEPARTMENT_CYCLE;
            case ROOT_DEPARTMENT_IMMUTABLE -> ErrorCode.ROOT_DEPARTMENT_IMMUTABLE;
            case INVALID_FIELD -> invalidFieldCode;
        };
        String detail = e.getField() == null ? e.getMessage() : e.getField() + ": " + e.getMessage();
        return new BusinessException(code, detail);
    }

    /** 允许 user-directory 异常在统一映射处处理。 */
    @FunctionalInterface
    private interface UserDirectoryCall<T> {
        T run();
    }
}
