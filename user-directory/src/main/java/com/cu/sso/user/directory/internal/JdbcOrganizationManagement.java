package com.cu.sso.user.directory.internal;

import com.cu.sso.user.directory.CreateDepartmentCommand;
import com.cu.sso.user.directory.DepartmentDetail;
import com.cu.sso.user.directory.DepartmentNode;
import com.cu.sso.user.directory.DepartmentSummary;
import com.cu.sso.user.directory.OrganizationManagement;
import com.cu.sso.user.directory.UpdateDepartmentCommand;
import com.cu.sso.user.directory.UserDirectoryException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 组织机构管理的 Jdbc 实现：部门编码稳定、单根树、归档代替删除。
 *
 * @author kewen
 * @since 2026-12-08
 */
public final class JdbcOrganizationManagement implements OrganizationManagement {

    private static final long ROOT_DEPT_ID = 0L;

    private static final String DEPT_SELECT = """
            SELECT d.id, d.dept_code, d.name, d.parent_id, d.sort_order, d.archived,
                   d.create_time, d.update_time,
                   (SELECT COUNT(*) FROM ud_user_dept ud WHERE ud.dept_id = d.id) AS user_count
            FROM ud_dept d
            """;

    private final JdbcClient jdbcClient;

    private final TransactionTemplate transactionTemplate;

    public JdbcOrganizationManagement(JdbcClient jdbcClient, PlatformTransactionManager transactionManager) {
        this.jdbcClient = jdbcClient;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    public List<DepartmentNode> tree(boolean includeArchived) {
        String sql = DEPT_SELECT
                + (includeArchived ? "" : " WHERE d.archived = 0")
                + " ORDER BY d.parent_id, d.sort_order, d.id";
        List<DeptRow> rows = jdbcClient.sql(sql).query((rs, rowNum) -> new DeptRow(
                rs.getLong("id"),
                rs.getString("dept_code"),
                rs.getString("name"),
                rs.getLong("parent_id"),
                rs.getInt("sort_order"),
                rs.getInt("archived") == 1,
                rs.getInt("user_count"),
                rs.getLong("create_time"),
                rs.getLong("update_time"))).list();

        Map<Long, List<DeptRow>> childrenByParent = new LinkedHashMap<>();
        DeptRow root = null;
        for (DeptRow row : rows) {
            if (row.id() == ROOT_DEPT_ID) {
                root = row;
            } else {
                // 根部门的 parent_id 也是 0，不能把自己放进自己的 children，否则递归会自循环。
                childrenByParent.computeIfAbsent(row.parentId(), key -> new ArrayList<>()).add(row);
            }
        }
        if (root == null) {
            return List.of();
        }
        return List.of(toNode(root, childrenByParent));
    }

    @Override
    public List<DepartmentSummary> list(boolean includeArchived) {
        String sql = DEPT_SELECT
                + (includeArchived ? "" : " WHERE d.archived = 0")
                + " ORDER BY d.parent_id, d.sort_order, d.id";
        return jdbcClient.sql(sql).query((rs, rowNum) -> new DepartmentSummary(
                rs.getLong("id"),
                rs.getString("dept_code"),
                rs.getString("name"),
                rs.getLong("parent_id"),
                rs.getInt("sort_order"),
                rs.getInt("archived") == 1,
                rs.getInt("user_count"))).list();
    }

    @Override
    public DepartmentDetail getDepartment(long id) {
        return loadDetail(id);
    }

    @Override
    public DepartmentDetail createDepartment(CreateDepartmentCommand command) {
        if (command == null) {
            throw fieldError("request", "REQUIRED");
        }
        String deptCode = requireText(command.deptCode(), "deptCode", 64);
        String name = requireText(command.name(), "name", 128);
        long parentId = command.parentId() == null ? ROOT_DEPT_ID : command.parentId();
        int sortOrder = command.sortOrder() == null ? 0 : command.sortOrder();

        requireCodeUnique(deptCode, null);
        requireParentAvailable(parentId);
        requireSiblingNameUnique(parentId, name, null);

        long now = Instant.now().getEpochSecond();
        long id = transactionTemplate.execute(status -> {
            jdbcClient.sql("""
                            INSERT INTO ud_dept
                              (dept_code, name, parent_id, sort_order, archived, create_time, update_time)
                            VALUES
                              (:deptCode, :name, :parentId, :sortOrder, 0, :createTime, :updateTime)
                            """)
                    .param("deptCode", deptCode)
                    .param("name", name)
                    .param("parentId", parentId)
                    .param("sortOrder", sortOrder)
                    .param("createTime", now)
                    .param("updateTime", now)
                    .update();
            return jdbcClient.sql("SELECT last_insert_rowid()").query(Long.class).single();
        });
        return loadDetail(id);
    }

    @Override
    public DepartmentDetail updateDepartment(long id, UpdateDepartmentCommand command) {
        if (command == null) {
            throw fieldError("request", "REQUIRED");
        }
        DeptRow existing = loadRow(id);
        long parentId = command.parentId() == null ? existing.parentId() : command.parentId();
        String name = command.name() == null ? existing.name() : requireText(command.name(), "name", 128);
        int sortOrder = command.sortOrder() == null ? existing.sortOrder() : command.sortOrder();

        if (id == ROOT_DEPT_ID && parentId != ROOT_DEPT_ID) {
            throw new UserDirectoryException(UserDirectoryException.Code.ROOT_DEPARTMENT_IMMUTABLE,
                    "parentId", "root department cannot be moved");
        }
        if (parentId != existing.parentId()) {
            requireParentAvailable(parentId);
            requireNoCycle(id, parentId);
        }
        requireSiblingNameUnique(parentId, name, id);

        long now = Instant.now().getEpochSecond();
        transactionTemplate.executeWithoutResult(status -> jdbcClient.sql("""
                        UPDATE ud_dept
                        SET name = :name, parent_id = :parentId, sort_order = :sortOrder,
                            update_time = :updateTime
                        WHERE id = :id
                        """)
                .param("name", name)
                .param("parentId", parentId)
                .param("sortOrder", sortOrder)
                .param("updateTime", now)
                .param("id", id)
                .update());
        return loadDetail(id);
    }

    @Override
    public DepartmentDetail archiveDepartment(long id) {
        if (id == ROOT_DEPT_ID) {
            throw new UserDirectoryException(UserDirectoryException.Code.ROOT_DEPARTMENT_IMMUTABLE,
                    "id", "root department cannot be archived");
        }
        DeptRow existing = loadRow(id);
        if (existing.archived()) {
            return loadDetail(id);
        }
        int childCount = countById("SELECT COUNT(*) FROM ud_dept WHERE parent_id = :id", id);
        if (childCount > 0) {
            throw new UserDirectoryException(UserDirectoryException.Code.DEPARTMENT_HAS_CHILDREN,
                    "id", "department still has children: " + childCount);
        }
        int userCount = countById("SELECT COUNT(*) FROM ud_user_dept WHERE dept_id = :id", id);
        if (userCount > 0) {
            throw new UserDirectoryException(UserDirectoryException.Code.DEPARTMENT_HAS_USERS,
                    "id", "department still has users: " + userCount);
        }

        long now = Instant.now().getEpochSecond();
        transactionTemplate.executeWithoutResult(status -> jdbcClient.sql("""
                        UPDATE ud_dept SET archived = 1, update_time = :updateTime WHERE id = :id
                        """)
                .param("updateTime", now)
                .param("id", id)
                .update());
        return loadDetail(id);
    }

    private DepartmentNode toNode(DeptRow row, Map<Long, List<DeptRow>> childrenByParent) {
        List<DepartmentNode> children = childrenByParent.getOrDefault(row.id(), List.of()).stream()
                .map(child -> toNode(child, childrenByParent))
                .toList();
        return new DepartmentNode(
                row.id(),
                row.deptCode(),
                row.name(),
                row.parentId(),
                row.sortOrder(),
                row.archived(),
                row.userCount(),
                children);
    }

    private DepartmentDetail loadDetail(long id) {
        DeptRow row = loadRow(id);
        return new DepartmentDetail(
                row.id(),
                row.deptCode(),
                row.name(),
                row.parentId(),
                row.sortOrder(),
                row.archived(),
                row.userCount(),
                row.createdAt(),
                row.updatedAt());
    }

    private DeptRow loadRow(long id) {
        return jdbcClient.sql(DEPT_SELECT + " WHERE d.id = :id")
                .param("id", id)
                .query((rs, rowNum) -> new DeptRow(
                        rs.getLong("id"),
                        rs.getString("dept_code"),
                        rs.getString("name"),
                        rs.getLong("parent_id"),
                        rs.getInt("sort_order"),
                        rs.getInt("archived") == 1,
                        rs.getInt("user_count"),
                        rs.getLong("create_time"),
                        rs.getLong("update_time")))
                .optional()
                .orElseThrow(() -> new UserDirectoryException(
                        UserDirectoryException.Code.DEPARTMENT_NOT_FOUND, "id", "department not found"));
    }

    private void requireCodeUnique(String deptCode, Long excludeId) {
        Map<String, Object> params = new HashMap<>();
        params.put("deptCode", deptCode);
        String sql = "SELECT COUNT(*) FROM ud_dept WHERE dept_code = :deptCode";
        if (excludeId != null) {
            sql += " AND id <> :excludeId";
            params.put("excludeId", excludeId);
        }
        int count = jdbcClient.sql(sql).params(params).query(Integer.class).single();
        if (count > 0) {
            throw new UserDirectoryException(UserDirectoryException.Code.DEPARTMENT_ALREADY_EXISTS,
                    "deptCode", "department code already exists");
        }
    }

    private void requireSiblingNameUnique(long parentId, String name, Long excludeId) {
        Map<String, Object> params = new HashMap<>();
        params.put("parentId", parentId);
        params.put("name", name);
        String sql = "SELECT COUNT(*) FROM ud_dept WHERE parent_id = :parentId AND name = :name";
        if (excludeId != null) {
            sql += " AND id <> :excludeId";
            params.put("excludeId", excludeId);
        }
        int count = jdbcClient.sql(sql).params(params).query(Integer.class).single();
        if (count > 0) {
            throw new UserDirectoryException(UserDirectoryException.Code.DEPARTMENT_ALREADY_EXISTS,
                    "name", "sibling department name already exists");
        }
    }

    private void requireParentAvailable(long parentId) {
        DeptRow parent = jdbcClient.sql(DEPT_SELECT + " WHERE d.id = :id")
                .param("id", parentId)
                .query((rs, rowNum) -> new DeptRow(
                        rs.getLong("id"),
                        rs.getString("dept_code"),
                        rs.getString("name"),
                        rs.getLong("parent_id"),
                        rs.getInt("sort_order"),
                        rs.getInt("archived") == 1,
                        rs.getInt("user_count"),
                        rs.getLong("create_time"),
                        rs.getLong("update_time")))
                .optional()
                .orElseThrow(() -> new UserDirectoryException(
                        UserDirectoryException.Code.DEPARTMENT_NOT_FOUND, "parentId", "parent department not found"));
        if (parent.archived()) {
            throw new UserDirectoryException(UserDirectoryException.Code.DEPARTMENT_NOT_FOUND,
                    "parentId", "parent department is archived");
        }
    }

    /** 从目标父部门向上走，遇到当前部门说明会形成环；visited 防止脏数据无限循环。 */
    private void requireNoCycle(long departmentId, long parentId) {
        Set<Long> visited = new HashSet<>();
        long current = parentId;
        while (current != ROOT_DEPT_ID) {
            if (current == departmentId) {
                throw new UserDirectoryException(UserDirectoryException.Code.DEPARTMENT_CYCLE,
                        "parentId", "moving department would create a cycle");
            }
            if (!visited.add(current)) {
                throw new UserDirectoryException(UserDirectoryException.Code.DEPARTMENT_CYCLE,
                        "parentId", "existing department hierarchy contains a cycle");
            }
            Long next = jdbcClient.sql("SELECT parent_id FROM ud_dept WHERE id = :id")
                    .param("id", current)
                    .query(Long.class)
                    .optional()
                    .orElse(null);
            if (next == null) {
                break;
            }
            current = next;
        }
        if (parentId == departmentId) {
            throw new UserDirectoryException(UserDirectoryException.Code.DEPARTMENT_CYCLE,
                    "parentId", "department cannot be its own parent");
        }
    }

    private int countById(String sql, long id) {
        return jdbcClient.sql(sql).param("id", id).query(Integer.class).single();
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

    private UserDirectoryException fieldError(String field, String error) {
        return new UserDirectoryException(UserDirectoryException.Code.INVALID_FIELD, field, field + ": " + error);
    }

    /** 部门读取行，避免在树构建和详情映射之间重复 SQL。 */
    private record DeptRow(long id, String deptCode, String name, long parentId, int sortOrder,
                           boolean archived, int userCount, long createdAt, long updatedAt) {
    }
}
