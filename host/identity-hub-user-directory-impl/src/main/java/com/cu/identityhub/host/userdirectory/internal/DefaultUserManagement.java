package com.cu.identityhub.host.userdirectory.internal;

import com.cu.identityhub.host.userdirectory.CreateUserCommand;
import com.cu.identityhub.host.userdirectory.DepartmentDetail;
import com.cu.identityhub.host.userdirectory.DepartmentErrors;
import com.cu.identityhub.host.userdirectory.PasswordCredentialManager;
import com.cu.identityhub.host.userdirectory.UpdateUserCommand;
import com.cu.identityhub.host.userdirectory.UserDetail;
import com.cu.identityhub.host.userdirectory.UserDirectoryException;
import com.cu.identityhub.host.userdirectory.UserErrors;
import com.cu.identityhub.host.userdirectory.UserManagement;
import com.cu.identityhub.host.userdirectory.UserPage;
import com.cu.identityhub.host.userdirectory.UserQuery;
import com.cu.identityhub.host.userdirectory.UserSummary;
import com.cu.identityhub.host.userdirectory.internal.repository.OrganizationRepository;
import com.cu.identityhub.host.userdirectory.internal.repository.UserCreateRow;
import com.cu.identityhub.host.userdirectory.internal.repository.UserListQuery;
import com.cu.identityhub.host.userdirectory.internal.repository.UserManagementRepository;
import com.cu.identityhub.host.userdirectory.internal.repository.UserProfileUpdate;
import com.cu.identityhub.host.userdirectory.internal.repository.UserStatus;
import com.cu.identityhub.host.userdirectory.internal.repository.UserUniqueField;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 用户管理的默认实现：账号、凭据、部门关系在同一事务内完成；
 * 业务校验和事务边界保留在本类，数据访问只通过仓储接口。
 *
 * @author kewen
 * @since 2026-12-08
 */
public final class DefaultUserManagement implements UserManagement {

    private static final int DEFAULT_PAGE_SIZE = 20;

    private static final int MAX_PAGE_SIZE = 200;

    /** 用户管理仓储。 */
    private final UserManagementRepository userRepository;

    /** 组织机构仓储，用于部门存在性和后代校验。 */
    private final OrganizationRepository organizationRepository;

    /** 密码凭据管理器。 */
    private final PasswordCredentialManager credentialManager;

    /** 账号、凭据和部门关系的事务模板。 */
    private final TransactionTemplate transactionTemplate;

    public DefaultUserManagement(UserManagementRepository userRepository,
                                 OrganizationRepository organizationRepository,
                                 PasswordCredentialManager credentialManager,
                                 PlatformTransactionManager transactionManager) {
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.credentialManager = credentialManager;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    public UserPage listUsers(UserQuery query) {
        UserQuery normalized = query == null
                ? new UserQuery(null, null, false, null, null, null, null, null, null)
                : query;
        int page = normalizePage(normalized.page());
        int size = normalizeSize(normalized.size());

        String keyword = trimToNull(normalized.keyword());
        List<Long> deptIds = null;
        if (normalized.deptId() != null) {
            deptIds = deptIds(normalized.deptId(), normalized.includeDescendants());
            if (deptIds.isEmpty()) {
                return new UserPage(List.of(), 0, page, size);
            }
        }
        Integer enabled = normalized.enabled() == null ? null : (normalized.enabled() ? 1 : 0);
        Integer locked = normalized.locked() == null ? null : (normalized.locked() ? 1 : 0);
        int archived = Boolean.TRUE.equals(normalized.archived()) ? 1 : 0;
        UserListQuery criteria = new UserListQuery(
                keyword == null ? null : "%" + keyword + "%",
                deptIds,
                Boolean.TRUE.equals(normalized.primaryOnly()),
                enabled,
                locked,
                archived);

        long total = userRepository.countUsers(criteria);
        if (total == 0) {
            return new UserPage(List.of(), 0, page, size);
        }

        long offset = (long) (page - 1) * size;
        List<UserSummary> items = userRepository.findUsers(criteria, size, offset);
        return new UserPage(items, Math.toIntExact(total), page, size);
    }

    @Override
    public UserDetail getUser(long id) {
        return userRepository.findUserDetail(id)
                .orElseThrow(() -> new UserDirectoryException(
                        UserErrors.USER_NOT_FOUND, "id", "user not found"));
    }

    @Override
    public UserDetail createUser(CreateUserCommand command) {
        if (command == null) {
            throw fieldError("request", "REQUIRED");
        }
        String employeeNo = requireText(command.employeeNo(), "employeeNo", 64);
        String username = requireText(command.username(), "username", 64);
        String name = trimToNull(command.name());
        String nickName = trimToNull(command.nickName());
        String email = normalizeEmail(command.email());
        String phone = trimToNull(command.phone());
        Integer gender = validateGender(command.gender());
        boolean enabled = command.enabled() == null || command.enabled();
        String password = trimToNull(command.password());
        List<Long> partTimeDeptIds = normalizeIds(command.partTimeDeptIds());

        validateDepartments(command.primaryDeptId(), partTimeDeptIds);
        requireNoUserConflict(UserUniqueField.EMPLOYEE_NO, employeeNo, null);
        requireNoUserConflict(UserUniqueField.USERNAME, username, null);
        if (email != null) {
            requireNoUserConflict(UserUniqueField.EMAIL, email, null);
        }
        if (phone != null) {
            requireNoUserConflict(UserUniqueField.PHONE, phone, null);
        }

        long now = Instant.now().toEpochMilli();
        try {
            long id = Objects.requireNonNull(transactionTemplate.execute(status -> {
                long userId = userRepository.insertUser(new UserCreateRow(
                        employeeNo, username, name, nickName, email, phone, gender, enabled, now, now));
                if (password == null) {
                    credentialManager.setEnabled(userId, true);
                } else {
                    credentialManager.setPassword(userId, password);
                }
                insertDepartments(userId, command.primaryDeptId(), partTimeDeptIds, now);
                return userId;
            }));
            return getUser(id);
        } catch (DataAccessException e) {
            throw mapConstraint(e);
        }
    }

    @Override
    public UserDetail updateUser(long id, UpdateUserCommand command) {
        if (command == null) {
            throw fieldError("request", "REQUIRED");
        }
        requireUser(id);
        String username = requireText(command.username(), "username", 64);
        String name = trimToNull(command.name());
        String nickName = trimToNull(command.nickName());
        String email = normalizeEmail(command.email());
        String phone = trimToNull(command.phone());
        Integer gender = validateGender(command.gender());
        List<Long> partTimeDeptIds = normalizeIds(command.partTimeDeptIds());

        validateDepartments(command.primaryDeptId(), partTimeDeptIds);
        requireNoUserConflict(UserUniqueField.USERNAME, username, id);
        if (email != null) {
            requireNoUserConflict(UserUniqueField.EMAIL, email, id);
        }
        if (phone != null) {
            requireNoUserConflict(UserUniqueField.PHONE, phone, id);
        }

        long now = Instant.now().toEpochMilli();
        try {
            transactionTemplate.executeWithoutResult(status -> {
                userRepository.updateUserProfile(id, new UserProfileUpdate(
                        username, name, nickName, email, phone, gender, now));
                // 部门集合整体替换，避免先删主部门再补造成中间态。
                userRepository.deleteUserDepartments(id);
                insertDepartments(id, command.primaryDeptId(), partTimeDeptIds, now);
            });
        } catch (DataAccessException e) {
            throw mapConstraint(e);
        }
        return getUser(id);
    }

    @Override
    public UserDetail setEnabled(long id, boolean enabled) {
        return updateStatus(id, UserStatus.ENABLED, enabled);
    }

    @Override
    public UserDetail setLocked(long id, boolean locked) {
        return updateStatus(id, UserStatus.LOCKED, locked);
    }

    @Override
    public UserDetail setArchived(long id, boolean archived) {
        return updateStatus(id, UserStatus.ARCHIVED, archived);
    }

    @Override
    public void resetPassword(long id, String newPassword) {
        requireUser(id);
        if (newPassword == null || newPassword.isBlank()) {
            throw fieldError("password", "REQUIRED");
        }
        credentialManager.setPassword(id, newPassword);
    }

    @Override
    public void setCredentialEnabled(long id, boolean enabled) {
        requireUser(id);
        credentialManager.setEnabled(id, enabled);
    }

    /** 三个状态字段共用同一条更新路径，避免各自漏掉用户存在性校验。 */
    private UserDetail updateStatus(long id, UserStatus status, boolean value) {
        requireUser(id);
        transactionTemplate.executeWithoutResult(transactionStatus ->
                userRepository.updateStatus(id, status, value));
        return getUser(id);
    }

    private void insertDepartments(long userId, long primaryDeptId, List<Long> partTimeDeptIds, long now) {
        userRepository.insertUserDepartment(userId, primaryDeptId, true, now);
        for (Long deptId : partTimeDeptIds) {
            userRepository.insertUserDepartment(userId, deptId, false, now);
        }
    }

    private void validateDepartments(long primaryDeptId, List<Long> partTimeDeptIds) {
        Set<Long> allIds = new LinkedHashSet<>();
        if (!allIds.add(primaryDeptId)) {
            throw fieldError("primaryDeptId", "REQUIRED");
        }
        for (Long deptId : partTimeDeptIds) {
            if (!allIds.add(deptId)) {
                throw new UserDirectoryException(
                        UserErrors.DUPLICATE_DEPARTMENT_ASSIGNMENT,
                        "deptIds", "duplicate department assignment");
            }
        }
        for (Long deptId : allIds) {
            DepartmentDetail dept = organizationRepository.findDetail(deptId).orElseThrow(() ->
                    new UserDirectoryException(
                            DepartmentErrors.DEPARTMENT_NOT_FOUND, "deptId", "department not found"));
            if (dept.archived()) {
                throw new UserDirectoryException(DepartmentErrors.DEPARTMENT_NOT_FOUND,
                        "deptId", "department is archived");
            }
        }
    }

    private List<Long> deptIds(long deptId, boolean includeDescendants) {
        if (!includeDescendants) {
            return List.of(deptId);
        }
        return organizationRepository.findDeptIdsWithDescendants(deptId);
    }

    private void requireNoUserConflict(UserUniqueField field, String value, Long excludeId) {
        if (userRepository.existsByUniqueField(field, value, excludeId)) {
            throw new UserDirectoryException(UserErrors.USER_ALREADY_EXISTS,
                    fieldName(field), fieldName(field) + " already exists");
        }
    }

    private String fieldName(UserUniqueField field) {
        return switch (field) {
            case EMPLOYEE_NO -> "employeeNo";
            case USERNAME -> "username";
            case EMAIL -> "email";
            case PHONE -> "phone";
        };
    }

    private void requireUser(long id) {
        if (!userRepository.existsById(id)) {
            throw new UserDirectoryException(UserErrors.USER_NOT_FOUND,
                    "id", "user not found");
        }
    }

    private List<Long> normalizeIds(List<Long> ids) {
        if (ids == null) {
            return List.of();
        }
        // 保留重复项，交给 validateDepartments 明确拒绝，不能静默去重。
        List<Long> result = new ArrayList<>();
        for (Long id : ids) {
            if (id != null) {
                result.add(id);
            }
        }
        return result;
    }

    private int normalizePage(Integer page) {
        return page == null || page < 1 ? 1 : page;
    }

    private int normalizeSize(Integer size) {
        if (size == null || size < 1) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }

    private Integer validateGender(Integer gender) {
        if (gender == null) {
            return null;
        }
        if (gender < 1 || gender > 3) {
            throw fieldError("gender", "UNSUPPORTED");
        }
        return gender;
    }

    private String normalizeEmail(String email) {
        String trimmed = trimToNull(email);
        return trimmed == null ? null : trimmed.toLowerCase();
    }

    private String requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw fieldError(field, "REQUIRED");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw fieldError(field, "TOO_LONG");
        }
        return trimmed;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private UserDirectoryException fieldError(String field, String error) {
        return new UserDirectoryException(UserErrors.INVALID_USER_FIELD, field, field + ": " + error);
    }

    private UserDirectoryException mapConstraint(DataAccessException exception) {
        String message = exception.getMessage() == null ? "" : exception.getMessage().toLowerCase();
        if (message.contains("employee_no")) {
            return new UserDirectoryException(UserErrors.USER_ALREADY_EXISTS,
                    "employeeNo", "employeeNo already exists");
        }
        if (message.contains("username")) {
            return new UserDirectoryException(UserErrors.USER_ALREADY_EXISTS,
                    "username", "username already exists");
        }
        if (message.contains("email")) {
            return new UserDirectoryException(UserErrors.USER_ALREADY_EXISTS,
                    "email", "email already exists");
        }
        if (message.contains("phone")) {
            return new UserDirectoryException(UserErrors.USER_ALREADY_EXISTS,
                    "phone", "phone already exists");
        }
        return new UserDirectoryException(UserErrors.USER_ALREADY_EXISTS,
                null, "user already exists");
    }
}
