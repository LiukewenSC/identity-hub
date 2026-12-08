package com.cu.sso.user.directory.internal;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.cu.sso.user.directory.CreateUserCommand;
import com.cu.sso.user.directory.DepartmentAssignment;
import com.cu.sso.user.directory.PasswordCredentialManager;
import com.cu.sso.user.directory.UpdateUserCommand;
import com.cu.sso.user.directory.UserDetail;
import com.cu.sso.user.directory.UserDirectoryException;
import com.cu.sso.user.directory.UserManagement;
import com.cu.sso.user.directory.UserPage;
import com.cu.sso.user.directory.UserQuery;
import com.cu.sso.user.directory.UserSummary;
import com.cu.sso.user.directory.internal.entity.UdDeptEntity;
import com.cu.sso.user.directory.internal.entity.UdUserCredentialEntity;
import com.cu.sso.user.directory.internal.entity.UdUserDeptEntity;
import com.cu.sso.user.directory.internal.entity.UdUserEntity;
import com.cu.sso.user.directory.internal.mapper.UserSummaryRow;
import com.cu.sso.user.directory.internal.mapper.UdDeptMapper;
import com.cu.sso.user.directory.internal.mapper.UdUserCredentialMapper;
import com.cu.sso.user.directory.internal.mapper.UdUserDeptMapper;
import com.cu.sso.user.directory.internal.mapper.UdUserMapper;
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
 * 参数校验、事务边界和错误码映射保留在本类，SQL 全部下沉到 Mapper。
 *
 * @author kewen
 * @since 2026-12-08
 */
public final class DefaultUserManagement implements UserManagement {

    private static final int DEFAULT_PAGE_SIZE = 20;

    private static final int MAX_PAGE_SIZE = 200;

    private final UdUserMapper userMapper;

    private final UdUserCredentialMapper credentialMapper;

    private final UdDeptMapper deptMapper;

    private final UdUserDeptMapper userDeptMapper;

    private final PasswordCredentialManager credentialManager;

    private final TransactionTemplate transactionTemplate;

    public DefaultUserManagement(UdUserMapper userMapper, UdUserCredentialMapper credentialMapper,
                                 UdDeptMapper deptMapper, UdUserDeptMapper userDeptMapper,
                                 PasswordCredentialManager credentialManager,
                                 PlatformTransactionManager transactionManager) {
        this.userMapper = userMapper;
        this.credentialMapper = credentialMapper;
        this.deptMapper = deptMapper;
        this.userDeptMapper = userDeptMapper;
        this.credentialManager = credentialManager;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    public UserPage listUsers(UserQuery query) {
        UserQuery normalized = query == null
                ? new UserQuery(null, null, false, null, null, null, null, null)
                : query;
        int page = normalizePage(normalized.page());
        int size = normalizeSize(normalized.size());

        String keyword = trimToNull(normalized.keyword());
        String keywordPattern = keyword == null ? null : "%" + keyword + "%";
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

        long total = userMapper.countUsers(keywordPattern, deptIds, enabled, locked, archived);
        if (total == 0) {
            return new UserPage(List.of(), 0, page, size);
        }

        long offset = (long) (page - 1) * size;
        List<UserSummary> items = userMapper.listUsers(
                        keywordPattern, deptIds, enabled, locked, archived, size, offset)
                .stream()
                .map(this::toSummary)
                .toList();
        return new UserPage(items, total, page, size);
    }

    @Override
    public UserDetail getUser(long id) {
        UdUserEntity user = loadUser(id);
        UdUserCredentialEntity credential = loadCredential(id);
        List<DepartmentAssignment> departments = departments(id);
        return new UserDetail(
                user.getId(),
                user.getEmployeeNo(),
                user.getUsername(),
                user.getName(),
                user.getNickName(),
                displayName(user.getName(), user.getNickName(), user.getUsername()),
                user.getEmail(),
                user.getPhone(),
                user.getGender(),
                user.isEnabled(),
                user.isLocked(),
                user.isArchived(),
                departments,
                credential != null && credential.getPassword() != null && !credential.getPassword().isBlank(),
                credential != null && credential.isEnabled(),
                credential == null ? null : credential.getPasswordExpiredTime(),
                credential == null ? null : credential.getAccountLockedDeadline(),
                user.getCreateTime(),
                user.getUpdateTime());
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
        requireNoUserConflict("employeeNo", employeeNo, null);
        requireNoUserConflict("username", username, null);
        if (email != null) {
            requireNoUserConflict("email", email, null);
        }
        if (phone != null) {
            requireNoUserConflict("phone", phone, null);
        }

        long now = Instant.now().getEpochSecond();
        try {
            long id = Objects.requireNonNull(transactionTemplate.execute(status -> {
                UdUserEntity user = new UdUserEntity();
                user.setEmployeeNo(employeeNo);
                user.setUsername(username);
                user.setName(name);
                user.setNickName(nickName);
                user.setEmail(email);
                user.setPhone(phone);
                user.setGender(gender);
                user.setEnabled(enabled);
                user.setLocked(false);
                user.setArchived(false);
                user.setCreateTime(now);
                user.setUpdateTime(now);
                userMapper.insert(user);
                long userId = user.getId();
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
        loadUser(id);
        String username = requireText(command.username(), "username", 64);
        String name = trimToNull(command.name());
        String nickName = trimToNull(command.nickName());
        String email = normalizeEmail(command.email());
        String phone = trimToNull(command.phone());
        Integer gender = validateGender(command.gender());
        List<Long> partTimeDeptIds = normalizeIds(command.partTimeDeptIds());

        validateDepartments(command.primaryDeptId(), partTimeDeptIds);
        requireNoUserConflict("username", username, id);
        if (email != null) {
            requireNoUserConflict("email", email, id);
        }
        if (phone != null) {
            requireNoUserConflict("phone", phone, id);
        }

        long now = Instant.now().getEpochSecond();
        try {
            transactionTemplate.executeWithoutResult(status -> {
                userMapper.update(null, Wrappers.<UdUserEntity>lambdaUpdate()
                        .eq(UdUserEntity::getId, id)
                        .set(UdUserEntity::getUsername, username)
                        .set(UdUserEntity::getName, name)
                        .set(UdUserEntity::getNickName, nickName)
                        .set(UdUserEntity::getEmail, email)
                        .set(UdUserEntity::getPhone, phone)
                        .set(UdUserEntity::getGender, gender)
                        .set(UdUserEntity::getUpdateTime, now));
                // 部门集合整体替换，避免先删主部门再补造成中间态。
                userDeptMapper.delete(Wrappers.<UdUserDeptEntity>lambdaQuery()
                        .eq(UdUserDeptEntity::getUserId, id));
                insertDepartments(id, command.primaryDeptId(), partTimeDeptIds, now);
            });
        } catch (DataAccessException e) {
            throw mapConstraint(e);
        }
        return getUser(id);
    }

    @Override
    public UserDetail setEnabled(long id, boolean enabled) {
        return updateStatus(id, UdUserEntity::isEnabled, enabled);
    }

    @Override
    public UserDetail setLocked(long id, boolean locked) {
        return updateStatus(id, UdUserEntity::isLocked, locked);
    }

    @Override
    public UserDetail setArchived(long id, boolean archived) {
        return updateStatus(id, UdUserEntity::isArchived, archived);
    }

    @Override
    public void resetPassword(long id, String newPassword) {
        loadUser(id);
        if (newPassword == null || newPassword.isBlank()) {
            throw fieldError("password", "REQUIRED");
        }
        credentialManager.setPassword(id, newPassword);
    }

    @Override
    public void setCredentialEnabled(long id, boolean enabled) {
        loadUser(id);
        credentialManager.setEnabled(id, enabled);
    }

    /** 三个状态字段共用同一条更新路径，避免各自漏掉用户存在性校验。 */
    private UserDetail updateStatus(long id, SFunction<UdUserEntity, ?> column, boolean value) {
        loadUser(id);
        long now = Instant.now().getEpochSecond();
        transactionTemplate.executeWithoutResult(status -> userMapper.update(null,
                Wrappers.<UdUserEntity>lambdaUpdate()
                        .eq(UdUserEntity::getId, id)
                        .set(column, value)
                        .set(UdUserEntity::getUpdateTime, now)));
        return getUser(id);
    }

    private void insertDepartments(long userId, long primaryDeptId, List<Long> partTimeDeptIds, long now) {
        insertDepartment(userId, primaryDeptId, true, now);
        for (Long deptId : partTimeDeptIds) {
            insertDepartment(userId, deptId, false, now);
        }
    }

    private void insertDepartment(long userId, long deptId, boolean primary, long now) {
        UdUserDeptEntity entity = new UdUserDeptEntity();
        entity.setUserId(userId);
        entity.setDeptId(deptId);
        entity.setPrimaryAssignment(primary);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        userDeptMapper.insert(entity);
    }

    private void validateDepartments(long primaryDeptId, List<Long> partTimeDeptIds) {
        Set<Long> allIds = new LinkedHashSet<>();
        if (!allIds.add(primaryDeptId)) {
            throw fieldError("primaryDeptId", "REQUIRED");
        }
        for (Long deptId : partTimeDeptIds) {
            if (!allIds.add(deptId)) {
                throw new UserDirectoryException(
                        UserDirectoryException.Code.DUPLICATE_DEPARTMENT_ASSIGNMENT,
                        "deptIds", "duplicate department assignment");
            }
        }
        for (Long deptId : allIds) {
            UdDeptEntity dept = loadDept(deptId);
            if (dept.isArchived()) {
                throw new UserDirectoryException(UserDirectoryException.Code.DEPARTMENT_NOT_FOUND,
                        "deptId", "department is archived");
            }
        }
    }

    private UdDeptEntity loadDept(long id) {
        UdDeptEntity dept = deptMapper.selectById(id);
        if (dept == null) {
            throw new UserDirectoryException(
                    UserDirectoryException.Code.DEPARTMENT_NOT_FOUND, "deptId", "department not found");
        }
        return dept;
    }

    private UdUserEntity loadUser(long id) {
        UdUserEntity user = userMapper.selectById(id);
        if (user == null) {
            throw new UserDirectoryException(
                    UserDirectoryException.Code.USER_NOT_FOUND, "id", "user not found");
        }
        return user;
    }

    private UdUserCredentialEntity loadCredential(long userId) {
        return credentialMapper.selectOne(Wrappers.<UdUserCredentialEntity>lambdaQuery()
                .eq(UdUserCredentialEntity::getUserId, userId));
    }

    private List<DepartmentAssignment> departments(long userId) {
        return userDeptMapper.findAssignments(userId).stream()
                .map(row -> new DepartmentAssignment(
                        row.getId(),
                        row.getDeptCode(),
                        row.getDeptName(),
                        row.isPrimaryFlag()))
                .toList();
    }

    private List<Long> deptIds(long deptId, boolean includeDescendants) {
        if (!includeDescendants) {
            return List.of(deptId);
        }
        return deptMapper.findDeptIdsWithDescendants(deptId);
    }

    private void requireNoUserConflict(String field, String value, Long excludeId) {
        long count = switch (field) {
            case "employeeNo" -> countBy(UdUserEntity::getEmployeeNo, value, excludeId);
            case "username" -> countBy(UdUserEntity::getUsername, value, excludeId);
            case "email" -> countBy(UdUserEntity::getEmail, value, excludeId);
            case "phone" -> countBy(UdUserEntity::getPhone, value, excludeId);
            default -> throw new IllegalArgumentException("unsupported unique field");
        };
        if (count > 0) {
            throw new UserDirectoryException(UserDirectoryException.Code.USER_ALREADY_EXISTS,
                    field, field + " already exists");
        }
    }

    private long countBy(SFunction<UdUserEntity, ?> column, String value, Long excludeId) {
        return userMapper.selectCount(Wrappers.<UdUserEntity>lambdaQuery()
                .eq(column, value)
                .ne(excludeId != null, UdUserEntity::getId, excludeId));
    }

    private UserSummary toSummary(UserSummaryRow row) {
        return new UserSummary(
                row.getId(),
                row.getEmployeeNo(),
                row.getUsername(),
                row.getName(),
                row.getNickName(),
                displayName(row.getName(), row.getNickName(), row.getUsername()),
                row.getEmail(),
                row.getPhone(),
                row.getGender(),
                row.isEnabled(),
                row.isLocked(),
                row.isArchived(),
                row.getPrimaryDeptId(),
                row.getPrimaryDeptCode(),
                row.getPrimaryDeptName(),
                row.getPartTimeCount());
    }

    private String displayName(String name, String nickName, String username) {
        if (nickName != null && !nickName.isBlank()) {
            return nickName;
        }
        if (name != null && !name.isBlank()) {
            return name;
        }
        return username;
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
        return new UserDirectoryException(UserDirectoryException.Code.INVALID_FIELD, field, field + ": " + error);
    }

    private UserDirectoryException mapConstraint(DataAccessException exception) {
        String message = exception.getMessage() == null ? "" : exception.getMessage().toLowerCase();
        if (message.contains("employee_no")) {
            return new UserDirectoryException(UserDirectoryException.Code.USER_ALREADY_EXISTS,
                    "employeeNo", "employeeNo already exists");
        }
        if (message.contains("username")) {
            return new UserDirectoryException(UserDirectoryException.Code.USER_ALREADY_EXISTS,
                    "username", "username already exists");
        }
        if (message.contains("email")) {
            return new UserDirectoryException(UserDirectoryException.Code.USER_ALREADY_EXISTS,
                    "email", "email already exists");
        }
        if (message.contains("phone")) {
            return new UserDirectoryException(UserDirectoryException.Code.USER_ALREADY_EXISTS,
                    "phone", "phone already exists");
        }
        return new UserDirectoryException(UserDirectoryException.Code.USER_ALREADY_EXISTS,
                null, "user already exists");
    }
}
