package com.cu.sso.user.directory.internal;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cu.sso.user.directory.CreateDepartmentCommand;
import com.cu.sso.user.directory.DepartmentDetail;
import com.cu.sso.user.directory.DepartmentNode;
import com.cu.sso.user.directory.DepartmentSummary;
import com.cu.sso.user.directory.OrganizationManagement;
import com.cu.sso.user.directory.UpdateDepartmentCommand;
import com.cu.sso.user.directory.UserDirectoryException;
import com.cu.sso.user.directory.internal.entity.UdDeptEntity;
import com.cu.sso.user.directory.internal.entity.UdUserDeptEntity;
import com.cu.sso.user.directory.internal.mapper.DeptRow;
import com.cu.sso.user.directory.internal.mapper.UdDeptMapper;
import com.cu.sso.user.directory.internal.mapper.UdUserDeptMapper;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 组织机构管理的默认实现：部门编码稳定、单根树、归档代替删除。
 *
 * <p>业务校验和事务边界保留在本类，SQL 全部下沉到 Mapper。</p>
 *
 * @author kewen
 * @since 2026-12-08
 */
public final class DefaultOrganizationManagement implements OrganizationManagement {

    private static final long ROOT_DEPT_ID = 0L;

    private final UdDeptMapper deptMapper;

    private final UdUserDeptMapper userDeptMapper;

    private final TransactionTemplate transactionTemplate;

    public DefaultOrganizationManagement(UdDeptMapper deptMapper, UdUserDeptMapper userDeptMapper,
                                         PlatformTransactionManager transactionManager) {
        this.deptMapper = deptMapper;
        this.userDeptMapper = userDeptMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    public List<DepartmentNode> tree(boolean includeArchived) {
        List<DeptRow> rows = deptMapper.listDeptRows(includeArchived);
        Map<Long, List<DeptRow>> childrenByParent = new LinkedHashMap<>();
        DeptRow root = null;
        for (DeptRow row : rows) {
            if (row.getId() == ROOT_DEPT_ID) {
                root = row;
            } else {
                // 根部门的 parent_id 也是 0，不能把自己放进自己的 children，否则递归会自循环。
                childrenByParent.computeIfAbsent(row.getParentId(), key -> new ArrayList<>()).add(row);
            }
        }
        if (root == null) {
            return List.of();
        }
        return List.of(toNode(root, childrenByParent));
    }

    @Override
    public List<DepartmentSummary> list(boolean includeArchived) {
        return deptMapper.listDeptRows(includeArchived).stream()
                .map(row -> new DepartmentSummary(
                        row.getId(),
                        row.getDeptCode(),
                        row.getName(),
                        row.getParentId(),
                        row.getSortOrder(),
                        row.isArchived(),
                        row.getUserCount()))
                .toList();
    }

    @Override
    public DepartmentDetail getDepartment(long id) {
        return toDetail(loadRow(id));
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
            UdDeptEntity entity = new UdDeptEntity();
            entity.setDeptCode(deptCode);
            entity.setName(name);
            entity.setParentId(parentId);
            entity.setSortOrder(sortOrder);
            entity.setArchived(false);
            entity.setCreateTime(now);
            entity.setUpdateTime(now);
            deptMapper.insert(entity);
            return entity.getId();
        });
        return loadDetail(id);
    }

    @Override
    public DepartmentDetail updateDepartment(long id, UpdateDepartmentCommand command) {
        if (command == null) {
            throw fieldError("request", "REQUIRED");
        }
        DeptRow existing = loadRow(id);
        long parentId = command.parentId() == null ? existing.getParentId() : command.parentId();
        String name = command.name() == null ? existing.getName() : requireText(command.name(), "name", 128);
        int sortOrder = command.sortOrder() == null ? existing.getSortOrder() : command.sortOrder();

        if (id == ROOT_DEPT_ID && parentId != ROOT_DEPT_ID) {
            throw new UserDirectoryException(UserDirectoryException.Code.ROOT_DEPARTMENT_IMMUTABLE,
                    "parentId", "root department cannot be moved");
        }
        if (parentId != existing.getParentId()) {
            requireParentAvailable(parentId);
            requireNoCycle(id, parentId);
        }
        requireSiblingNameUnique(parentId, name, id);

        long now = Instant.now().getEpochSecond();
        transactionTemplate.executeWithoutResult(status -> deptMapper.update(null,
                Wrappers.<UdDeptEntity>lambdaUpdate()
                        .eq(UdDeptEntity::getId, id)
                        .set(UdDeptEntity::getName, name)
                        .set(UdDeptEntity::getParentId, parentId)
                        .set(UdDeptEntity::getSortOrder, sortOrder)
                        .set(UdDeptEntity::getUpdateTime, now)));
        return loadDetail(id);
    }

    @Override
    public DepartmentDetail archiveDepartment(long id) {
        if (id == ROOT_DEPT_ID) {
            throw new UserDirectoryException(UserDirectoryException.Code.ROOT_DEPARTMENT_IMMUTABLE,
                    "id", "root department cannot be archived");
        }
        DeptRow existing = loadRow(id);
        if (existing.isArchived()) {
            return toDetail(existing);
        }
        long childCount = deptMapper.selectCount(Wrappers.<UdDeptEntity>lambdaQuery()
                .eq(UdDeptEntity::getParentId, id));
        if (childCount > 0) {
            throw new UserDirectoryException(UserDirectoryException.Code.DEPARTMENT_HAS_CHILDREN,
                    "id", "department still has children: " + childCount);
        }
        long userCount = userDeptMapper.selectCount(Wrappers.<UdUserDeptEntity>lambdaQuery()
                .eq(UdUserDeptEntity::getDeptId, id));
        if (userCount > 0) {
            throw new UserDirectoryException(UserDirectoryException.Code.DEPARTMENT_HAS_USERS,
                    "id", "department still has users: " + userCount);
        }

        long now = Instant.now().getEpochSecond();
        transactionTemplate.executeWithoutResult(status -> deptMapper.update(null,
                Wrappers.<UdDeptEntity>lambdaUpdate()
                        .eq(UdDeptEntity::getId, id)
                        .set(UdDeptEntity::isArchived, true)
                        .set(UdDeptEntity::getUpdateTime, now)));
        return loadDetail(id);
    }

    private DepartmentNode toNode(DeptRow row, Map<Long, List<DeptRow>> childrenByParent) {
        List<DepartmentNode> children = childrenByParent.getOrDefault(row.getId(), List.of()).stream()
                .map(child -> toNode(child, childrenByParent))
                .toList();
        return new DepartmentNode(
                row.getId(),
                row.getDeptCode(),
                row.getName(),
                row.getParentId(),
                row.getSortOrder(),
                row.isArchived(),
                row.getUserCount(),
                children);
    }

    private DepartmentDetail loadDetail(long id) {
        return toDetail(loadRow(id));
    }

    private DepartmentDetail toDetail(DeptRow row) {
        return new DepartmentDetail(
                row.getId(),
                row.getDeptCode(),
                row.getName(),
                row.getParentId(),
                row.getSortOrder(),
                row.isArchived(),
                row.getUserCount(),
                row.getCreatedAt(),
                row.getUpdatedAt());
    }

    private DeptRow loadRow(long id) {
        DeptRow row = deptMapper.findDeptRow(id);
        if (row == null) {
            throw new UserDirectoryException(UserDirectoryException.Code.DEPARTMENT_NOT_FOUND,
                    "id", "department not found");
        }
        return row;
    }

    private void requireCodeUnique(String deptCode, Long excludeId) {
        long count = deptMapper.selectCount(Wrappers.<UdDeptEntity>lambdaQuery()
                .eq(UdDeptEntity::getDeptCode, deptCode)
                .ne(excludeId != null, UdDeptEntity::getId, excludeId));
        if (count > 0) {
            throw new UserDirectoryException(UserDirectoryException.Code.DEPARTMENT_ALREADY_EXISTS,
                    "deptCode", "department code already exists");
        }
    }

    private void requireSiblingNameUnique(long parentId, String name, Long excludeId) {
        long count = deptMapper.selectCount(Wrappers.<UdDeptEntity>lambdaQuery()
                .eq(UdDeptEntity::getParentId, parentId)
                .eq(UdDeptEntity::getName, name)
                .ne(excludeId != null, UdDeptEntity::getId, excludeId));
        if (count > 0) {
            throw new UserDirectoryException(UserDirectoryException.Code.DEPARTMENT_ALREADY_EXISTS,
                    "name", "sibling department name already exists");
        }
    }

    private void requireParentAvailable(long parentId) {
        UdDeptEntity parent = deptMapper.selectById(parentId);
        if (parent == null) {
            throw new UserDirectoryException(UserDirectoryException.Code.DEPARTMENT_NOT_FOUND,
                    "parentId", "parent department not found");
        }
        if (parent.isArchived()) {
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
            UdDeptEntity dept = deptMapper.selectById(current);
            if (dept == null || dept.getParentId() == null) {
                break;
            }
            current = dept.getParentId();
        }
        if (parentId == departmentId) {
            throw new UserDirectoryException(UserDirectoryException.Code.DEPARTMENT_CYCLE,
                    "parentId", "department cannot be its own parent");
        }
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
}
