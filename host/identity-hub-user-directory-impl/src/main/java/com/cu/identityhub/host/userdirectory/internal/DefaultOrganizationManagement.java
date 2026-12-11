package com.cu.identityhub.host.userdirectory.internal;

import com.cu.identityhub.host.userdirectory.CreateDepartmentCommand;
import com.cu.identityhub.host.userdirectory.DepartmentDetail;
import com.cu.identityhub.host.userdirectory.DepartmentErrors;
import com.cu.identityhub.host.userdirectory.DepartmentNode;
import com.cu.identityhub.host.userdirectory.DepartmentSummary;
import com.cu.identityhub.host.userdirectory.OrganizationManagement;
import com.cu.identityhub.host.userdirectory.UpdateDepartmentCommand;
import com.cu.identityhub.host.userdirectory.UserDirectoryException;
import com.cu.identityhub.host.userdirectory.internal.repository.DepartmentUpdateRow;
import com.cu.identityhub.host.userdirectory.internal.repository.OrganizationRepository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 组织机构管理的默认实现：部门编码稳定、单根树、归档代替删除。
 *
 * <p>业务校验和事务边界保留在本类，数据访问只通过仓储接口。</p>
 *
 * @author kewen
 * @since 2026-12-08
 */
public final class DefaultOrganizationManagement implements OrganizationManagement {

    /** 组织机构仓储。 */
    private final OrganizationRepository organizationRepository;

    /** 部门写入的事务模板。 */
    private final TransactionTemplate transactionTemplate;

    public DefaultOrganizationManagement(OrganizationRepository organizationRepository,
                                         PlatformTransactionManager transactionManager) {
        this.organizationRepository = organizationRepository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    public List<DepartmentNode> tree(boolean includeArchived) {
        return organizationRepository.tree(includeArchived);
    }

    @Override
    public List<DepartmentSummary> list(boolean includeArchived) {
        return organizationRepository.list(includeArchived);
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
        long rootId = organizationRepository.findRootDeptId();
        long parentId = command.parentId() == null ? rootId : command.parentId();
        int sortOrder = command.sortOrder() == null ? 0 : command.sortOrder();

        requireCodeUnique(deptCode, null);
        requireParentAvailable(parentId);
        requireSiblingNameUnique(parentId, name, null);

        long now = Instant.now().toEpochMilli();
        long id = transactionTemplate.execute(status -> organizationRepository.createDepartment(
                new CreateDepartmentCommand(deptCode, name, parentId, sortOrder), now));
        return loadDetail(id);
    }

    @Override
    public DepartmentDetail updateDepartment(long id, UpdateDepartmentCommand command) {
        if (command == null) {
            throw fieldError("request", "REQUIRED");
        }
        DepartmentDetail existing = loadDetail(id);
        long rootId = organizationRepository.findRootDeptId();
        boolean root = id == rootId;
        Long parentId;
        if (root) {
            if (command.parentId() != null) {
                throw new UserDirectoryException(DepartmentErrors.ROOT_DEPARTMENT_IMMUTABLE,
                        "parentId", "root department cannot be moved");
            }
            parentId = null;
        } else {
            parentId = command.parentId() == null ? rootId : command.parentId();
        }
        String name = command.name() == null ? existing.name() : requireText(command.name(), "name", 128);
        int sortOrder = command.sortOrder() == null ? existing.sortOrder() : command.sortOrder();

        if (!root && !parentId.equals(existing.parentId())) {
            requireParentAvailable(parentId);
            requireNoCycle(id, parentId);
        }
        if (!root) {
            requireSiblingNameUnique(parentId, name, id);
        }

        long now = Instant.now().toEpochMilli();
        transactionTemplate.executeWithoutResult(status -> organizationRepository.updateDepartment(
                id, new DepartmentUpdateRow(name, parentId, sortOrder), now));
        return loadDetail(id);
    }

    @Override
    public DepartmentDetail archiveDepartment(long id) {
        if (id == organizationRepository.findRootDeptId()) {
            throw new UserDirectoryException(DepartmentErrors.ROOT_DEPARTMENT_IMMUTABLE,
                    "id", "root department cannot be archived");
        }
        DepartmentDetail existing = loadDetail(id);
        if (existing.archived()) {
            return existing;
        }
        long childCount = organizationRepository.countChildren(id);
        if (childCount > 0) {
            throw new UserDirectoryException(DepartmentErrors.DEPARTMENT_HAS_CHILDREN,
                    "id", "department still has children: " + childCount);
        }
        long userCount = organizationRepository.countUsers(id);
        if (userCount > 0) {
            throw new UserDirectoryException(DepartmentErrors.DEPARTMENT_HAS_USERS,
                    "id", "department still has users: " + userCount);
        }

        long now = Instant.now().toEpochMilli();
        transactionTemplate.executeWithoutResult(status -> organizationRepository.archiveDepartment(id, now));
        return loadDetail(id);
    }

    private DepartmentDetail loadDetail(long id) {
        return organizationRepository.findDetail(id)
                .orElseThrow(() -> new UserDirectoryException(
                        DepartmentErrors.DEPARTMENT_NOT_FOUND, "id", "department not found"));
    }

    private void requireCodeUnique(String deptCode, Long excludeId) {
        if (organizationRepository.existsCode(deptCode, excludeId)) {
            throw new UserDirectoryException(DepartmentErrors.DEPARTMENT_ALREADY_EXISTS,
                    "deptCode", "department code already exists");
        }
    }

    private void requireSiblingNameUnique(Long parentId, String name, Long excludeId) {
        if (organizationRepository.existsSiblingName(parentId, name, excludeId)) {
            throw new UserDirectoryException(DepartmentErrors.DEPARTMENT_ALREADY_EXISTS,
                    "name", "sibling department name already exists");
        }
    }

    private void requireParentAvailable(long parentId) {
        DepartmentDetail parent = organizationRepository.findDetail(parentId).orElseThrow(() ->
                new UserDirectoryException(DepartmentErrors.DEPARTMENT_NOT_FOUND,
                        "parentId", "parent department not found"));
        if (parent.archived()) {
            throw new UserDirectoryException(DepartmentErrors.DEPARTMENT_NOT_FOUND,
                    "parentId", "parent department is archived");
        }
    }

    /** 从目标父部门向上走，遇到当前部门说明会形成环；visited 防止脏数据无限循环。 */
    private void requireNoCycle(long departmentId, long parentId) {
        Set<Long> visited = new HashSet<>();
        long rootId = organizationRepository.findRootDeptId();
        long current = parentId;
        while (current != rootId) {
            if (current == departmentId) {
                throw new UserDirectoryException(DepartmentErrors.DEPARTMENT_CYCLE,
                        "parentId", "moving department would create a cycle");
            }
            if (!visited.add(current)) {
                throw new UserDirectoryException(DepartmentErrors.DEPARTMENT_CYCLE,
                        "parentId", "existing department hierarchy contains a cycle");
            }
            DepartmentDetail dept = organizationRepository.findDetail(current).orElse(null);
            if (dept == null || dept.parentId() == null) {
                break;
            }
            current = dept.parentId();
        }
        if (parentId == departmentId) {
            throw new UserDirectoryException(DepartmentErrors.DEPARTMENT_CYCLE,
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
        return new UserDirectoryException(DepartmentErrors.INVALID_DEPARTMENT_FIELD, field, field + ": " + error);
    }
}
