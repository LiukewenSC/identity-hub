package com.cu.identityhub.host.userdirectory.internal.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cu.identityhub.host.userdirectory.CreateDepartmentCommand;
import com.cu.identityhub.host.userdirectory.DepartmentDetail;
import com.cu.identityhub.host.userdirectory.DepartmentIdentity;
import com.cu.identityhub.host.userdirectory.DepartmentNode;
import com.cu.identityhub.host.userdirectory.DepartmentSummary;
import com.cu.identityhub.host.userdirectory.internal.entity.UdDeptEntity;
import com.cu.identityhub.host.userdirectory.internal.entity.UdUserDeptEntity;
import com.cu.identityhub.host.userdirectory.internal.mapper.DeptRow;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdDeptMapper;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserDeptMapper;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 组织机构仓储的 MyBatis-Plus 实现：实体和 Mapper 结果行只在本类内部使用，
 * 向上返回 DepartmentNode、DepartmentSummary、DepartmentDetail。
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class MybatisOrganizationRepository implements OrganizationRepository {

    private static final String ROOT_DEPT_CODE = "ROOT";

    /** 部门 Mapper。 */
    private final UdDeptMapper deptMapper;

    /** 用户部门关系 Mapper。 */
    private final UdUserDeptMapper userDeptMapper;

    public MybatisOrganizationRepository(UdDeptMapper deptMapper, UdUserDeptMapper userDeptMapper) {
        this.deptMapper = deptMapper;
        this.userDeptMapper = userDeptMapper;
    }

    @Override
    public long findRootDeptId() {
        UdDeptEntity root = deptMapper.selectOne(Wrappers.<UdDeptEntity>lambdaQuery()
                .eq(UdDeptEntity::getDeptCode, ROOT_DEPT_CODE));
        if (root == null) {
            throw new IllegalStateException("ROOT department is missing");
        }
        return root.getId();
    }

    @Override
    public long lockRootDepartmentRow() {
        // 当前读锁定根部门行：组织全树共一根，建/改/归档串行在该行上，持锁后建立的快照能看到上一个已提交层级。
        UdDeptEntity root = deptMapper.selectOne(Wrappers.<UdDeptEntity>lambdaQuery()
                .eq(UdDeptEntity::getDeptCode, ROOT_DEPT_CODE)
                .last("FOR UPDATE"));
        if (root == null) {
            throw new IllegalStateException("ROOT department is missing");
        }
        return root.getId();
    }

    @Override
    public List<DepartmentNode> tree(boolean includeArchived) {
        List<DeptRow> rows = deptMapper.listDeptRows(includeArchived);
        Map<Long, List<DeptRow>> childrenByParent = new LinkedHashMap<>();
        DeptRow root = null;
        for (DeptRow row : rows) {
            if (ROOT_DEPT_CODE.equals(row.getDeptCode())) {
                root = row;
            } else {
                // 根部门 parent_id 为 NULL，不能把它放进自己的 children，否则递归会自循环。
                childrenByParent.computeIfAbsent(row.getParentId(), key -> new ArrayList<>()).add(row);
            }
        }
        if (root == null) {
            return List.of();
        }
        return List.of(toNode(root, childrenByParent, new LinkedHashMap<>()));
    }

    @Override
    public List<DepartmentSummary> list(boolean includeArchived) {
        List<DeptRow> rows = deptMapper.listDeptRows(includeArchived);
        Map<Long, List<DeptRow>> childrenByParent = new LinkedHashMap<>();
        for (DeptRow row : rows) {
            childrenByParent.computeIfAbsent(row.getParentId(), key -> new ArrayList<>()).add(row);
        }
        Map<Long, Integer> subtreeCounts = new LinkedHashMap<>();
        return rows.stream()
                .map(row -> new DepartmentSummary(
                        row.getId(),
                        row.getDeptCode(),
                        row.getName(),
                        row.getParentId(),
                        row.getSortOrder(),
                        row.isArchived(),
                        row.getUserCount(),
                        row.getPrimaryUserCount(),
                        subtreePrimaryCount(row, childrenByParent, subtreeCounts)))
                .toList();
    }

    @Override
    public Optional<DepartmentDetail> findDetail(long id) {
        DeptRow row = deptMapper.findDeptRow(id);
        if (row == null) {
            return Optional.empty();
        }
        return Optional.of(toDetail(row, deptMapper.countSubtreePrimaryUsers(id)));
    }

    @Override
    public Optional<DepartmentIdentity> findIdentityByCode(String deptCode) {
        if (deptCode == null || deptCode.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(deptMapper.selectOne(Wrappers.<UdDeptEntity>lambdaQuery()
                        .eq(UdDeptEntity::getDeptCode, deptCode)
                        .eq(UdDeptEntity::isArchived, false)))
                .map(this::toIdentity);
    }

    @Override
    public Optional<DepartmentIdentity> findIdentityById(long deptId) {
        return Optional.ofNullable(deptMapper.selectById(deptId)).map(this::toIdentity);
    }

    @Override
    public List<DepartmentIdentity> listUserDepartments(long userId) {
        List<Long> deptIds = userDeptMapper.selectList(Wrappers.<UdUserDeptEntity>lambdaQuery()
                        .eq(UdUserDeptEntity::getUserId, userId))
                .stream()
                .map(UdUserDeptEntity::getDeptId)
                .toList();
        if (deptIds.isEmpty()) {
            return List.of();
        }
        return deptMapper.selectBatchIds(deptIds).stream()
                .filter(dept -> !dept.isArchived())
                .map(this::toIdentity)
                .sorted((a, b) -> a.deptCode().compareTo(b.deptCode()))
                .toList();
    }

    @Override
    public List<DepartmentIdentity> listAncestors(long deptId) {
        // 逐层批量取行：先整批取起点行，再按层收集父 ID 以 IN 一次取齐整层，
        // 层内各行父 ID 汇成下一层继续，直至根（parent_id 为空/0）。单部门链每层至多一个父 ID，
        // 批量取行与逐行单查结果等价，但取数入口统一为批量查询，避免逐行往返形态固化在调用面。
        List<UdDeptEntity> selfRows = fetchByIds(List.of(deptId));
        if (selfRows.isEmpty()) {
            return List.of();
        }
        // 脏数据里 parent_id 可能自引用或成环，visited 保证有限步终止（与逐行走法同一守卫）。
        Set<Long> visited = new HashSet<>();
        visited.add(deptId);
        List<UdDeptEntity> reverseParents = new ArrayList<>();
        List<Long> currentLevelIds = nextLevelIds(selfRows, visited);
        while (!currentLevelIds.isEmpty()) {
            Map<Long, UdDeptEntity> parentsById = new LinkedHashMap<>();
            for (UdDeptEntity parent : fetchByIds(currentLevelIds)) {
                parentsById.put(parent.getId(), parent);
            }
            List<UdDeptEntity> currentLevel = new ArrayList<>();
            for (Long parentId : currentLevelIds) {
                UdDeptEntity parent = parentsById.get(parentId);
                if (parent == null) {
                    // 父行缺失（脏引用）：该支链到此为止，与逐行走法在取不到行时停止一致。
                    continue;
                }
                // 归档上级不进结果但继续向上走：链上祖先的可见性不因中间层归档而中断。
                if (!parent.isArchived()) {
                    reverseParents.add(parent);
                }
                currentLevel.add(parent);
            }
            currentLevelIds = nextLevelIds(currentLevel, visited);
        }
        // 先拿到的是直接上级，反转后变成根在前、直接上级在后。
        Collections.reverse(reverseParents);
        return reverseParents.stream().map(this::toIdentity).toList();
    }

    /** 按 ID 集合批量取部门行（IN 查询）；空集合短路不查库。 */
    private List<UdDeptEntity> fetchByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return deptMapper.selectBatchIds(ids);
    }

    /**
     * 收集一层部门行的父 ID 作为下一层：为空、根标记 0 或已访问（成环/自引用）者不再向上。
     * visited 在此统一登记，保证归档层与成环层都不会被二次展开。
     */
    private List<Long> nextLevelIds(List<UdDeptEntity> level, Set<Long> visited) {
        List<Long> nextLevel = new ArrayList<>();
        for (UdDeptEntity dept : level) {
            Long parentId = dept.getParentId();
            if (parentId != null && parentId != 0L && visited.add(parentId)) {
                nextLevel.add(parentId);
            }
        }
        return nextLevel;
    }

    @Override
    public long createDepartment(CreateDepartmentCommand command, long now) {
        UdDeptEntity entity = new UdDeptEntity();
        entity.setDeptCode(command.deptCode().trim());
        entity.setName(command.name().trim());
        entity.setParentId(command.parentId() == null ? findRootDeptId() : command.parentId());
        entity.setSortOrder(command.sortOrder() == null ? 0 : command.sortOrder());
        entity.setArchived(false);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        deptMapper.insert(entity);
        return entity.getId();
    }

    @Override
    public void updateDepartment(long id, DepartmentUpdateRow row, long now) {
        deptMapper.update(null, Wrappers.<UdDeptEntity>lambdaUpdate()
                .eq(UdDeptEntity::getId, id)
                .set(UdDeptEntity::getName, row.name())
                .set(UdDeptEntity::getParentId, row.parentId())
                .set(UdDeptEntity::getSortOrder, row.sortOrder())
                .set(UdDeptEntity::getUpdateTime, now));
    }

    @Override
    public void archiveDepartment(long id, long now) {
        deptMapper.update(null, Wrappers.<UdDeptEntity>lambdaUpdate()
                .eq(UdDeptEntity::getId, id)
                .set(UdDeptEntity::isArchived, true)
                .set(UdDeptEntity::getUpdateTime, now));
    }

    @Override
    public boolean existsCode(String deptCode, Long excludeId) {
        return deptMapper.selectCount(Wrappers.<UdDeptEntity>lambdaQuery()
                .eq(UdDeptEntity::getDeptCode, deptCode)
                .ne(excludeId != null, UdDeptEntity::getId, excludeId)) > 0;
    }

    @Override
    public boolean existsSiblingName(Long parentId, String name, Long excludeId) {
        var query = Wrappers.<UdDeptEntity>lambdaQuery()
                .eq(UdDeptEntity::getName, name)
                .ne(excludeId != null, UdDeptEntity::getId, excludeId);
        if (parentId == null) {
            query.isNull(UdDeptEntity::getParentId);
        } else {
            query.eq(UdDeptEntity::getParentId, parentId);
        }
        return deptMapper.selectCount(query) > 0;
    }

    @Override
    public long countChildren(long id) {
        return deptMapper.selectCount(Wrappers.<UdDeptEntity>lambdaQuery()
                .eq(UdDeptEntity::getParentId, id));
    }

    @Override
    public long countUsers(long id) {
        return userDeptMapper.selectCount(Wrappers.<UdUserDeptEntity>lambdaQuery()
                .eq(UdUserDeptEntity::getDeptId, id));
    }

    @Override
    public List<Long> findDeptIdsWithDescendants(long deptId) {
        return deptMapper.findDeptIdsWithDescendants(deptId);
    }

    private DepartmentIdentity toIdentity(UdDeptEntity entity) {
        return new DepartmentIdentity(entity.getId(), entity.getDeptCode(), entity.getName(),
                entity.getParentId(), entity.isArchived());
    }

    private DepartmentNode toNode(DeptRow row, Map<Long, List<DeptRow>> childrenByParent,
                                  Map<Long, Integer> subtreeCounts) {
        List<DepartmentNode> children = childrenByParent.getOrDefault(row.getId(), List.of()).stream()
                .map(child -> toNode(child, childrenByParent, subtreeCounts))
                .toList();
        return new DepartmentNode(
                row.getId(),
                row.getDeptCode(),
                row.getName(),
                row.getParentId(),
                row.getSortOrder(),
                row.isArchived(),
                row.getUserCount(),
                row.getPrimaryUserCount(),
                subtreePrimaryCount(row, childrenByParent, subtreeCounts),
                children);
    }

    private DepartmentDetail toDetail(DeptRow row, long subtreePrimaryUserCount) {
        return new DepartmentDetail(
                row.getId(),
                row.getDeptCode(),
                row.getName(),
                row.getParentId(),
                row.getSortOrder(),
                row.isArchived(),
                row.getUserCount(),
                row.getPrimaryUserCount(),
                Math.toIntExact(subtreePrimaryUserCount),
                row.getCreatedAt(),
                row.getUpdatedAt(),
                Map.of());
    }

    /**
     * 自底向上汇总主部门人数。每个用户只有一个主部门，按子树求和即可去重；
     * 缓存避免同一节点被重复计算。
     */
    private int subtreePrimaryCount(DeptRow row, Map<Long, List<DeptRow>> childrenByParent,
                                    Map<Long, Integer> subtreeCounts) {
        Integer cached = subtreeCounts.get(row.getId());
        if (cached != null) {
            return cached;
        }
        int total = row.getPrimaryUserCount();
        for (DeptRow child : childrenByParent.getOrDefault(row.getId(), List.of())) {
            total += subtreePrimaryCount(child, childrenByParent, subtreeCounts);
        }
        subtreeCounts.put(row.getId(), total);
        return total;
    }
}
