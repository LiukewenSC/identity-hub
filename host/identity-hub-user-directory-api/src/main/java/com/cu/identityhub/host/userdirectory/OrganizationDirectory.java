package com.cu.identityhub.host.userdirectory;

import java.util.List;
import java.util.Optional;

/**
 * 组织机构只读目录：供授权主体解析按部门编码、用户部门和严格上级链查询。
 *
 * @author kewen
 * @since 2026-12-10
 */
public interface OrganizationDirectory {

    /** 按部门编码查询未归档部门。 */
    Optional<DepartmentIdentity> findByCode(String deptCode);

    /**
     * 按部门 ID 查询部门（包含已归档，供引用校验区分不存在与已归档）。
     *
     * @param deptId 部门 ID
     * @return 部门身份；不存在返回空
     */
    Optional<DepartmentIdentity> findById(long deptId);

    /** 查询用户关联的未归档部门。 */
    List<DepartmentIdentity> listUserDepartments(long userId);

    /**
     * 查询部门的严格上级链，不含自身和根部门，按根在前、直接上级在后返回。
     *
     * @param deptId 部门 ID
     * @return 未归档上级部门链；部门不存在或没有上级时返回空列表
     */
    List<DepartmentIdentity> listAncestors(long deptId);
}
