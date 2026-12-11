package com.cu.identityhub.host.userdirectory;

import java.util.List;

/**
 * 组织机构管理能力：供管理端查询部门树、创建、修改、移动、排序和归档部门。
 *
 * <p>部门编码创建后不可修改，删除语义为归档；存在子部门或关联用户时拒绝归档。</p>
 *
 * @author kewen
 * @since 2026-12-08
 */
public interface OrganizationManagement {

    /** 查询部门树，默认排除已归档部门。 */
    List<DepartmentNode> tree(boolean includeArchived);

    /** 查询扁平部门列表，供用户表单选择。 */
    List<DepartmentSummary> list(boolean includeArchived);

    /** 查询部门详情。 */
    DepartmentDetail getDepartment(long id);

    /** 创建部门；parentId 为空时挂在根部门下。 */
    DepartmentDetail createDepartment(CreateDepartmentCommand command);

    /** 修改部门名称、父部门或排序；部门编码不可修改。 */
    DepartmentDetail updateDepartment(long id, UpdateDepartmentCommand command);

    /** 归档部门。 */
    DepartmentDetail archiveDepartment(long id);
}
