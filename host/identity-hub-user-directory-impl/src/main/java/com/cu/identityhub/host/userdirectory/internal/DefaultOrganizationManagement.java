package com.cu.identityhub.host.userdirectory.internal;

import com.cu.identityhub.host.dictionary.DictionaryTypes;
import com.cu.identityhub.host.dictionary.DictionaryValueService;
import com.cu.identityhub.host.permission.AuthzCode;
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
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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

    /** 数据字典值服务：部门类型扩展值的同事务写入与详情装配。 */
    private final DictionaryValueService dictionaryValueService;

    public DefaultOrganizationManagement(OrganizationRepository organizationRepository,
                                         PlatformTransactionManager transactionManager,
                                         DictionaryValueService dictionaryValueService) {
        this.organizationRepository = organizationRepository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.dictionaryValueService = dictionaryValueService;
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
        return loadDetailWithDicts(id);
    }

    @Override
    public DepartmentDetail createDepartment(CreateDepartmentCommand command) {
        if (command == null) {
            throw fieldError("request", "REQUIRED");
        }
        String deptCode = requireText(command.deptCode(), "deptCode", 64);
        // 部门编码将拼入授权主体表达式（DEPT/RELATIONDEPT/DEPT_ROLE），必须与主体语法同字符集，写侧先拒绝避免脏数据入装载侧。
        if (!AuthzCode.isValid(deptCode)) {
            throw fieldError("deptCode", "INVALID_CODE");
        }
        String name = requireText(command.name(), "name", 128);
        int sortOrder = command.sortOrder() == null ? 0 : command.sortOrder();

        long now = Instant.now().toEpochMilli();
        // 父子/唯一校验移入事务并在锁根部门行后复检：并发建子/归档父时后到事务只能看到先到事务提交后的层级。
        long id = Objects.requireNonNull(transactionTemplate.execute(status -> {
            long rootId = organizationRepository.lockRootDepartmentRow();
            long parentId = command.parentId() == null ? rootId : command.parentId();
            requireCodeUnique(deptCode, null);
            requireParentAvailable(parentId);
            requireSiblingNameUnique(parentId, name, null);
            long createdId;
            try {
                createdId = organizationRepository.createDepartment(
                        new CreateDepartmentCommand(deptCode, name, parentId, sortOrder, command.dicts()), now);
            } catch (DuplicateKeyException e) {
                // 先查后插存在竞态窗口，并发重复提交由唯一键兜底，统一映射为既有已存在业务错误而非 500；
                // 编码与同级名称两唯一校验同属一错误码，竞态时统一以编码字段表述。
                throw new UserDirectoryException(DepartmentErrors.DEPARTMENT_ALREADY_EXISTS,
                        "deptCode", "department code already exists");
            }
            dictionaryValueService.replaceValues(DictionaryTypes.DEPT, createdId, command.dicts());
            return createdId;
        }));
        return loadDetailWithDicts(id);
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

        long now = Instant.now().toEpochMilli();
        // 父子/成环校验移入事务：锁根后重读当前部门再复检，并发互换父子时后到事务按已提交层级判定成环。
        transactionTemplate.executeWithoutResult(status -> {
            organizationRepository.lockRootDepartmentRow();
            DepartmentDetail current = loadDetail(id);
            if (!root && !parentId.equals(current.parentId())) {
                requireParentAvailable(parentId);
                requireNoCycle(id, parentId);
            }
            if (!root) {
                requireSiblingNameUnique(parentId, name, id);
            }
            organizationRepository.updateDepartment(
                    id, new DepartmentUpdateRow(name, parentId, sortOrder), now);
            dictionaryValueService.replaceValuesOnUpdate(DictionaryTypes.DEPT, id, command.dicts());
        });
        return loadDetailWithDicts(id);
    }

    @Override
    public DepartmentDetail archiveDepartment(long id) {
        if (id == organizationRepository.findRootDeptId()) {
            throw new UserDirectoryException(DepartmentErrors.ROOT_DEPARTMENT_IMMUTABLE,
                    "id", "root department cannot be archived");
        }
        DepartmentDetail existing = loadDetail(id);
        if (existing.archived()) {
            return loadDetailWithDicts(id);
        }

        long now = Instant.now().toEpochMilli();
        // 子节点/用户计数与归档同事务并在锁根后复检，避免并发新建子部门后把非叶子部门归档掉。
        transactionTemplate.executeWithoutResult(status -> {
            organizationRepository.lockRootDepartmentRow();
            if (loadDetail(id).archived()) {
                return;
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
            organizationRepository.archiveDepartment(id, now);
        });
        return loadDetailWithDicts(id);
    }

    private DepartmentDetail loadDetail(long id) {
        return organizationRepository.findDetail(id)
                .orElseThrow(() -> new UserDirectoryException(
                        DepartmentErrors.DEPARTMENT_NOT_FOUND, "id", "department not found"));
    }

    private DepartmentDetail loadDetailWithDicts(long id) {
        DepartmentDetail detail = loadDetail(id);
        Map<String, String> dicts = dictionaryValueService
                .mapValuesByTargets(DictionaryTypes.DEPT, List.of(id))
                .getOrDefault(id, Map.of());
        return new DepartmentDetail(
                detail.id(), detail.deptCode(), detail.name(), detail.parentId(), detail.sortOrder(),
                detail.archived(), detail.userCount(), detail.primaryUserCount(),
                detail.subtreePrimaryUserCount(), detail.createdAt(), detail.updatedAt(), dicts);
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
