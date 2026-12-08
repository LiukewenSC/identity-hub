package com.cu.sso.user.directory.internal;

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
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 用户管理的 Jdbc 实现：账号、凭据、部门关系在同一事务内完成。
 *
 * @author kewen
 * @since 2026-12-08
 */
public final class JdbcUserManagement implements UserManagement {

    private static final int DEFAULT_PAGE_SIZE = 20;

    private static final int MAX_PAGE_SIZE = 200;

    private static final String USER_FROM = """
            FROM ud_user u
            LEFT JOIN ud_user_dept pud ON pud.user_id = u.id AND pud.is_primary = 1
            LEFT JOIN ud_dept pd ON pd.id = pud.dept_id
            """;

    private final JdbcClient jdbcClient;

    private final PasswordCredentialManager credentialManager;

    private final TransactionTemplate transactionTemplate;

    public JdbcUserManagement(JdbcClient jdbcClient, PasswordCredentialManager credentialManager,
                              PlatformTransactionManager transactionManager) {
        this.jdbcClient = jdbcClient;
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

        Map<String, Object> params = new HashMap<>();
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        String keyword = trimToNull(normalized.keyword());
        if (keyword != null) {
            where.append("""
                     AND (u.employee_no LIKE :keyword OR u.username LIKE :keyword
                          OR u.name LIKE :keyword OR u.nick_name LIKE :keyword
                          OR u.email LIKE :keyword OR u.phone LIKE :keyword)
                    """);
            params.put("keyword", "%" + keyword + "%");
        }
        if (normalized.deptId() != null) {
            List<Long> deptIds = deptIds(normalized.deptId(), normalized.includeDescendants());
            if (deptIds.isEmpty()) {
                return new UserPage(List.of(), 0, page, size);
            }
            where.append(" AND u.id IN (SELECT user_id FROM ud_user_dept WHERE dept_id IN (:deptIds))");
            params.put("deptIds", deptIds);
        }
        if (normalized.enabled() != null) {
            where.append(" AND u.enabled = :enabled");
            params.put("enabled", normalized.enabled() ? 1 : 0);
        }
        if (normalized.locked() != null) {
            where.append(" AND u.locked = :locked");
            params.put("locked", normalized.locked() ? 1 : 0);
        }
        // archived 为空和 false 都表示只看未归档用户；true 才切换到归档列表。
        where.append(" AND u.archived = :archived");
        params.put("archived", Boolean.TRUE.equals(normalized.archived()) ? 1 : 0);

        long total = jdbcClient.sql("SELECT COUNT(*) " + USER_FROM + where)
                .params(params)
                .query(Long.class)
                .single();
        if (total == 0) {
            return new UserPage(List.of(), 0, page, size);
        }

        params.put("limit", size);
        params.put("offset", (long) (page - 1) * size);
        List<UserSummary> items = jdbcClient.sql("""
                        SELECT u.*, pd.id AS primary_dept_id, pd.dept_code AS primary_dept_code,
                               pd.name AS primary_dept_name,
                               (SELECT COUNT(*) FROM ud_user_dept x
                                 WHERE x.user_id = u.id AND x.is_primary = 0) AS part_time_count
                        """ + USER_FROM + where + " ORDER BY u.employee_no, u.id LIMIT :limit OFFSET :offset")
                .params(params)
                .query((rs, rowNum) -> mapSummary(rs))
                .list();
        return new UserPage(items, total, page, size);
    }

    @Override
    public UserDetail getUser(long id) {
        UserRow user = loadUser(id);
        CredentialRow credential = loadCredential(id);
        List<DepartmentAssignment> departments = departments(id);
        return new UserDetail(
                user.id(),
                user.employeeNo(),
                user.username(),
                user.name(),
                user.nickName(),
                displayName(user.name(), user.nickName(), user.username()),
                user.email(),
                user.phone(),
                user.gender(),
                user.enabled(),
                user.locked(),
                user.archived(),
                departments,
                credential != null && credential.password() != null && !credential.password().isBlank(),
                credential != null && credential.enabled(),
                credential == null ? null : credential.passwordExpiredTime(),
                credential == null ? null : credential.accountLockedDeadline(),
                user.createdAt(),
                user.updatedAt());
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
                jdbcClient.sql("""
                                INSERT INTO ud_user
                                  (employee_no, username, name, nick_name, email, phone, gender,
                                   enabled, locked, archived, create_time, update_time)
                                VALUES
                                  (:employeeNo, :username, :name, :nickName, :email, :phone, :gender,
                                   :enabled, 0, 0, :createTime, :updateTime)
                                """)
                        .param("employeeNo", employeeNo)
                        .param("username", username)
                        .param("name", name)
                        .param("nickName", nickName)
                        .param("email", email)
                        .param("phone", phone)
                        .param("gender", gender)
                        .param("enabled", enabled ? 1 : 0)
                        .param("createTime", now)
                        .param("updateTime", now)
                        .update();
                long userId = jdbcClient.sql("SELECT last_insert_rowid()").query(Long.class).single();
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
                jdbcClient.sql("""
                                UPDATE ud_user
                                SET username = :username, name = :name, nick_name = :nickName,
                                    email = :email, phone = :phone, gender = :gender,
                                    update_time = :updateTime
                                WHERE id = :id
                                """)
                        .param("username", username)
                        .param("name", name)
                        .param("nickName", nickName)
                        .param("email", email)
                        .param("phone", phone)
                        .param("gender", gender)
                        .param("updateTime", now)
                        .param("id", id)
                        .update();
                // 部门集合整体替换，避免先删主部门再补造成中间态。
                jdbcClient.sql("DELETE FROM ud_user_dept WHERE user_id = :id")
                        .param("id", id)
                        .update();
                insertDepartments(id, command.primaryDeptId(), partTimeDeptIds, now);
            });
        } catch (DataAccessException e) {
            throw mapConstraint(e);
        }
        return getUser(id);
    }

    @Override
    public UserDetail setEnabled(long id, boolean enabled) {
        return updateStatus(id, "enabled", enabled);
    }

    @Override
    public UserDetail setLocked(long id, boolean locked) {
        return updateStatus(id, "locked", locked);
    }

    @Override
    public UserDetail setArchived(long id, boolean archived) {
        return updateStatus(id, "archived", archived);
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
    private UserDetail updateStatus(long id, String column, boolean value) {
        loadUser(id);
        long now = Instant.now().getEpochSecond();
        transactionTemplate.executeWithoutResult(status -> jdbcClient.sql(
                        "UPDATE ud_user SET " + column + " = :value, update_time = :updateTime WHERE id = :id")
                .param("value", value ? 1 : 0)
                .param("updateTime", now)
                .param("id", id)
                .update());
        return getUser(id);
    }

    private void insertDepartments(long userId, long primaryDeptId, List<Long> partTimeDeptIds, long now) {
        jdbcClient.sql("""
                        INSERT INTO ud_user_dept (user_id, dept_id, is_primary, create_time, update_time)
                        VALUES (:userId, :deptId, 1, :createTime, :updateTime)
                        """)
                .param("userId", userId)
                .param("deptId", primaryDeptId)
                .param("createTime", now)
                .param("updateTime", now)
                .update();
        for (Long deptId : partTimeDeptIds) {
            jdbcClient.sql("""
                            INSERT INTO ud_user_dept (user_id, dept_id, is_primary, create_time, update_time)
                            VALUES (:userId, :deptId, 0, :createTime, :updateTime)
                            """)
                    .param("userId", userId)
                    .param("deptId", deptId)
                    .param("createTime", now)
                    .param("updateTime", now)
                    .update();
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
                        UserDirectoryException.Code.DUPLICATE_DEPARTMENT_ASSIGNMENT,
                        "deptIds", "duplicate department assignment");
            }
        }
        for (Long deptId : allIds) {
            DeptRow dept = loadDept(deptId);
            if (dept.archived()) {
                throw new UserDirectoryException(UserDirectoryException.Code.DEPARTMENT_NOT_FOUND,
                        "deptId", "department is archived");
            }
        }
    }

    private DeptRow loadDept(long id) {
        return jdbcClient.sql("SELECT id, dept_code, name, archived FROM ud_dept WHERE id = :id")
                .param("id", id)
                .query((rs, rowNum) -> new DeptRow(
                        rs.getLong("id"),
                        rs.getString("dept_code"),
                        rs.getString("name"),
                        rs.getInt("archived") == 1))
                .optional()
                .orElseThrow(() -> new UserDirectoryException(
                        UserDirectoryException.Code.DEPARTMENT_NOT_FOUND, "deptId", "department not found"));
    }

    private UserRow loadUser(long id) {
        return jdbcClient.sql("SELECT * FROM ud_user WHERE id = :id")
                .param("id", id)
                .query((rs, rowNum) -> mapUser(rs))
                .optional()
                .orElseThrow(() -> new UserDirectoryException(
                        UserDirectoryException.Code.USER_NOT_FOUND, "id", "user not found"));
    }

    private CredentialRow loadCredential(long userId) {
        return jdbcClient.sql("""
                        SELECT password, enabled, password_expired_time, account_locked_deadline
                        FROM ud_user_credential WHERE user_id = :userId
                        """)
                .param("userId", userId)
                .query((rs, rowNum) -> new CredentialRow(
                        rs.getString("password"),
                        rs.getInt("enabled") == 1,
                        toLong(rs.getObject("password_expired_time")),
                        toLong(rs.getObject("account_locked_deadline"))))
                .optional()
                .orElse(null);
    }

    private List<DepartmentAssignment> departments(long userId) {
        return jdbcClient.sql("""
                        SELECT d.id, d.dept_code, d.name, ud.is_primary
                        FROM ud_user_dept ud
                        JOIN ud_dept d ON d.id = ud.dept_id
                        WHERE ud.user_id = :userId
                        ORDER BY ud.is_primary DESC, d.sort_order, d.id
                        """)
                .param("userId", userId)
                .query((rs, rowNum) -> new DepartmentAssignment(
                        rs.getLong("id"),
                        rs.getString("dept_code"),
                        rs.getString("name"),
                        rs.getInt("is_primary") == 1))
                .list();
    }

    private List<Long> deptIds(long deptId, boolean includeDescendants) {
        if (!includeDescendants) {
            return List.of(deptId);
        }
        return jdbcClient.sql("""
                        WITH RECURSIVE dept_tree(id) AS (
                          SELECT id FROM ud_dept WHERE id = :deptId AND archived = 0
                          UNION
                          SELECT d.id FROM ud_dept d
                          JOIN dept_tree t ON d.parent_id = t.id
                          WHERE d.archived = 0
                        )
                        SELECT id FROM dept_tree
                        """)
                .param("deptId", deptId)
                .query(Long.class)
                .list();
    }

    private void requireNoUserConflict(String field, String value, Long excludeId) {
        String column = switch (field) {
            case "employeeNo" -> "employee_no";
            case "username" -> "username";
            case "email" -> "email";
            case "phone" -> "phone";
            default -> throw new IllegalArgumentException("unsupported unique field");
        };
        Map<String, Object> params = new HashMap<>();
        params.put("value", value);
        String sql = "SELECT COUNT(*) FROM ud_user WHERE " + column + " = :value";
        if (excludeId != null) {
            sql += " AND id <> :excludeId";
            params.put("excludeId", excludeId);
        }
        int count = jdbcClient.sql(sql).params(params).query(Integer.class).single();
        if (count > 0) {
            throw new UserDirectoryException(UserDirectoryException.Code.USER_ALREADY_EXISTS,
                    field, field + " already exists");
        }
    }

    private UserSummary mapSummary(ResultSet rs) throws SQLException {
        Long primaryDeptId = toLong(rs.getObject("primary_dept_id"));
        String name = rs.getString("name");
        String nickName = rs.getString("nick_name");
        String username = rs.getString("username");
        return new UserSummary(
                rs.getLong("id"),
                rs.getString("employee_no"),
                username,
                name,
                nickName,
                displayName(name, nickName, username),
                rs.getString("email"),
                rs.getString("phone"),
                toInteger(rs.getObject("gender")),
                rs.getInt("enabled") == 1,
                rs.getInt("locked") == 1,
                rs.getInt("archived") == 1,
                primaryDeptId,
                rs.getString("primary_dept_code"),
                rs.getString("primary_dept_name"),
                rs.getInt("part_time_count"));
    }

    private UserRow mapUser(ResultSet rs) throws SQLException {
        return new UserRow(
                rs.getLong("id"),
                rs.getString("employee_no"),
                rs.getString("username"),
                rs.getString("name"),
                rs.getString("nick_name"),
                rs.getString("email"),
                rs.getString("phone"),
                toInteger(rs.getObject("gender")),
                rs.getInt("enabled") == 1,
                rs.getInt("locked") == 1,
                rs.getInt("archived") == 1,
                rs.getLong("create_time"),
                rs.getLong("update_time"));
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

    private Long toLong(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    private Integer toInteger(Object value) {
        return value == null ? null : ((Number) value).intValue();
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

    private record UserRow(long id, String employeeNo, String username, String name, String nickName,
                           String email, String phone, Integer gender, boolean enabled, boolean locked,
                           boolean archived, long createdAt, long updatedAt) {
    }

    private record CredentialRow(String password, boolean enabled, Long passwordExpiredTime,
                                 Long accountLockedDeadline) {
    }

    private record DeptRow(long id, String deptCode, String name, boolean archived) {
    }
}
