package com.cu.sso.user.directory.internal.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cu.sso.user.directory.CreateDepartmentCommand;
import com.cu.sso.user.directory.DepartmentDetail;
import com.cu.sso.user.directory.DepartmentNode;
import com.cu.sso.user.directory.DepartmentSummary;
import com.cu.sso.user.directory.internal.entity.UdDeptEntity;
import com.cu.sso.user.directory.internal.entity.UdUserDeptEntity;
import com.cu.sso.user.directory.internal.mapper.DeptRow;
import com.cu.sso.user.directory.internal.mapper.UdDeptMapper;
import com.cu.sso.user.directory.internal.mapper.UdUserDeptMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 组织机构仓储的 MyBatis-Plus 实现：实体和 Mapper 结果行只在本类内部使用，
 * 向上返回 DepartmentNode、DepartmentSummary、DepartmentDetail。
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class MybatisOrganizationRepository implements OrganizationRepository {

    private static final long ROOT_DEPT_ID = 0L;

    private final UdDeptMapper deptMapper;

    private final UdUserDeptMapper userDeptMapper;

    /**
     * 创建组织机构仓储实现。
     *
     * @param deptMapper     部门 Mapper
     * @param userDeptMapper 用户部门关系 Mapper
     */
    public MybatisOrganizationRepository(UdDeptMapper deptMapper, UdUserDeptMapper userDeptMapper) {
        this.deptMapper = deptMapper;
        this.userDeptMapper = userDeptMapper;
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
    public Optional<DepartmentDetail> findDetail(long id) {
        return Optional.ofNullable(deptMapper.findDeptRow(id)).map(this::toDetail);
    }

    @Override
    public long createDepartment(CreateDepartmentCommand command, long now) {
        UdDeptEntity entity = new UdDeptEntity();
        entity.setDeptCode(command.deptCode().trim());
        entity.setName(command.name().trim());
        entity.setParentId(command.parentId() == null ? ROOT_DEPT_ID : command.parentId());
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
    public boolean existsSiblingName(long parentId, String name, Long excludeId) {
        return deptMapper.selectCount(Wrappers.<UdDeptEntity>lambdaQuery()
                .eq(UdDeptEntity::getParentId, parentId)
                .eq(UdDeptEntity::getName, name)
                .ne(excludeId != null, UdDeptEntity::getId, excludeId)) > 0;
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
}
