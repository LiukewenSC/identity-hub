package com.cu.identityhub.host.userdirectory.internal;

import com.cu.identityhub.host.dictionary.DictionaryTypes;
import com.cu.identityhub.host.dictionary.DictionaryValueService;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.file.StoredFileView;
import com.cu.identityhub.host.permission.AuthzCode;
import com.cu.identityhub.host.userdirectory.BindAvatarCommand;
import com.cu.identityhub.host.userdirectory.UserAvatarBizType;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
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

    /** 服务日志：只记录文件 ID 与失败类型，不记录文件内容或存储信息。 */
    private static final Logger log = LoggerFactory.getLogger(DefaultUserManagement.class);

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

    /** 文件存储服务，仅用于头像文件存在性/类型/归属校验与旧头像回收。 */
    private final FileStorageService fileStorageService;

    /** 数据字典值服务：用户类型扩展值的同事务写入与详情装配。 */
    private final DictionaryValueService dictionaryValueService;

    public DefaultUserManagement(UserManagementRepository userRepository,
                                 OrganizationRepository organizationRepository,
                                 PasswordCredentialManager credentialManager,
                                 PlatformTransactionManager transactionManager,
                                 FileStorageService fileStorageService,
                                 DictionaryValueService dictionaryValueService) {
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.credentialManager = credentialManager;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.fileStorageService = fileStorageService;
        this.dictionaryValueService = dictionaryValueService;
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
                keyword == null ? null : "%" + escapeLikeKeyword(keyword) + "%",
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
        UserDetail detail = userRepository.findUserDetail(id)
                .orElseThrow(() -> new UserDirectoryException(
                        UserErrors.USER_NOT_FOUND, "id", "user not found"));
        Map<String, String> dicts = dictionaryValueService
                .mapValuesByTargets(DictionaryTypes.USER, List.of(id))
                .getOrDefault(id, Map.of());
        return new UserDetail(
                detail.id(), detail.employeeNo(), detail.username(), detail.name(),
                detail.nickName(), detail.displayName(), detail.email(), detail.phone(),
                detail.gender(), detail.enabled(), detail.locked(), detail.archived(),
                detail.departments(), detail.passwordConfigured(), detail.credentialEnabled(),
                detail.passwordExpiredTime(), detail.accountLockedDeadline(),
                detail.createdAt(), detail.updatedAt(), detail.avatarFileId(), dicts);
    }

    @Override
    public UserDetail createUser(CreateUserCommand command) {
        if (command == null) {
            throw fieldError("request", "REQUIRED");
        }
        String employeeNo = requireText(command.employeeNo(), "employeeNo", 64);
        // 工号将拼入授权主体表达式（USER:<employeeNo>），必须与主体语法同字符集，写侧先拒绝避免脏数据入装载侧。
        if (!AuthzCode.isValid(employeeNo)) {
            throw fieldError("employeeNo", "INVALID_CODE");
        }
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
                dictionaryValueService.replaceValues(DictionaryTypes.USER, userId, command.dicts());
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
                dictionaryValueService.replaceValuesOnUpdate(DictionaryTypes.USER, id, command.dicts());
            });
        } catch (DataAccessException e) {
            throw mapConstraint(e);
        }
        return getUser(id);
    }

    /**
     * 绑定头像：先向文件服务校验就绪、类型与归属（校验失败绝不写库），
     * 再在事务内更新引用；提交后删除旧头像文件，删除失败只告警不回滚，
     * 因为旧文件已不可达，残留由文件清扫兜底，回滚反而会把用户卡在无效绑定上。
     */
    @Override
    public UserDetail bindAvatar(BindAvatarCommand command) {
        if (command == null) {
            throw fieldError("request", "REQUIRED");
        }
        // 一次加载同时完成存在性校验与旧头像引用读取，避免先查存在再查详情的重复往返。
        UserDetail before = getUser(command.userId());
        StoredFileView file = fileStorageService.getMetadata(command.fileId())
                .orElseThrow(() -> avatarInvalid());
        if (!UserAvatarBizType.USER_AVATAR.equals(file.bizType())) {
            throw avatarInvalid();
        }
        if (!command.administrator()) {
            if (command.actorUserId() != command.userId()) {
                throw avatarInvalid();
            }
            if (file.uploadedBy() == null || file.uploadedBy() != command.actorUserId()) {
                throw avatarInvalid();
            }
        }
        Long oldAvatarFileId = before.avatarFileId();
        long now = Instant.now().toEpochMilli();
        transactionTemplate.executeWithoutResult(status ->
                userRepository.updateAvatarFileId(command.userId(), command.fileId(), now));
        if (oldAvatarFileId != null && oldAvatarFileId != command.fileId()) {
            try {
                fileStorageService.delete(oldAvatarFileId);
            } catch (RuntimeException e) {
                log.warn("old avatar delete failed userId={} fileId={} errorType={}",
                        command.userId(), oldAvatarFileId, e.getClass().getSimpleName());
            }
        }
        return getUser(command.userId());
    }

    /** 头像文件无效（不存在/类型不符/归属不符），统一一个稳定错误避免存在性探测。 */
    private UserDirectoryException avatarInvalid() {
        return new UserDirectoryException(UserErrors.AVATAR_FILE_INVALID,
                "avatarFileId", "avatar file is invalid");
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

    /**
     * 转义 LIKE 通配符（! % _），使关键字按字面子串匹配（Mapper 侧 ESCAPE '!'）。
     * <p>不用反斜杠作转义符：MySQL 驱动对 SQL 文本中 `'\'` 的引号解析会把后续占位符吞进字符串字面量。</p>
     */
    private String escapeLikeKeyword(String keyword) {
        return keyword.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private UserDirectoryException mapConstraint(DataAccessException exception) {
        String message = exception.getMessage() == null ? "" : exception.getMessage().toLowerCase();
        // 仅重复键才映射为「已存在」；其它数据异常（连接、约束外错误）原样上抛走 500，
        // 避免把真实故障误报成字段冲突而掩盖根因。
        boolean duplicateKey = exception instanceof org.springframework.dao.DuplicateKeyException
                || message.contains("duplicate entry");
        if (!duplicateKey) {
            throw exception;
        }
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
