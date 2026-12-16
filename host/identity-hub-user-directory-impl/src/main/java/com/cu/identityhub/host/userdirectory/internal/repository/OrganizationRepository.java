package com.cu.identityhub.host.userdirectory.internal.repository;

import com.cu.identityhub.host.userdirectory.CreateDepartmentCommand;
import com.cu.identityhub.host.userdirectory.DepartmentDetail;
import com.cu.identityhub.host.userdirectory.DepartmentIdentity;
import com.cu.identityhub.host.userdirectory.DepartmentNode;
import com.cu.identityhub.host.userdirectory.DepartmentSummary;

import java.util.List;
import java.util.Optional;

/**
 * 组织机构仓储：向业务层返回部门 DTO/BO，不返回 MyBatis 实体。
 *
 * @author kewen
 * @since 2026-12-09
 */
public interface OrganizationRepository {

    /**
     * 查询部门树。
     *
     * @param includeArchived 是否包含已归档部门
     * @return 根部门列表
     */
    List<DepartmentNode> tree(boolean includeArchived);

    /**
     * 查询扁平部门列表。
     *
     * @param includeArchived 是否包含已归档部门
     * @return 部门列表
     */
    List<DepartmentSummary> list(boolean includeArchived);

    /**
     * 查询根部门 ID；根部门按 `dept_code=ROOT` 定位。
     *
     * @return 根部门 ID
     */
    long findRootDeptId();

    /**
     * 锁定根部门行（FOR UPDATE）并返回其 ID，供建/改/归档串行化父子层级校验；须在事务内作为首条读执行。
     *
     * @return 根部门 ID
     */
    long lockRootDepartmentRow();

    /**
     * 查询部门详情。
     *
     * @param id 部门 ID
     * @return 部门详情；不存在时为空
     */
    Optional<DepartmentDetail> findDetail(long id);

    /**
     * 按部门编码查询未归档部门身份。
     *
     * @param deptCode 部门编码
     * @return 部门身份；不存在或已归档时为空
     */
    Optional<DepartmentIdentity> findIdentityByCode(String deptCode);

    /**
     * 按部门 ID 查询部门身份（含已归档标记）。
     *
     * @param deptId 部门 ID
     * @return 部门身份；不存在时为空
     */
    Optional<DepartmentIdentity> findIdentityById(long deptId);

    /**
     * 查询用户关联的未归档部门身份。
     *
     * @param userId 用户 ID
     * @return 部门身份列表
     */
    List<DepartmentIdentity> listUserDepartments(long userId);

    /**
     * 查询部门的未归档严格上级链，不含自身和根部门。
     *
     * @param deptId 部门 ID
     * @return 根在前、直接上级在后的上级链
     */
    List<DepartmentIdentity> listAncestors(long deptId);

    /**
     * 插入部门并返回雪花主键。
     *
     * @param command 创建命令
     * @param now     写入时间，毫秒
     * @return 新部门 ID
     */
    long createDepartment(CreateDepartmentCommand command, long now);

    /**
     * 更新部门名称、父部门和排序。
     *
     * @param id  部门 ID
     * @param row 最终字段
     * @param now 写入时间
     */
    void updateDepartment(long id, DepartmentUpdateRow row, long now);

    /**
     * 归档部门。
     *
     * @param id  部门 ID
     * @param now 写入时间
     */
    void archiveDepartment(long id, long now);

    /**
     * 判断部门编码是否已存在。
     *
     * @param deptCode  部门编码
     * @param excludeId 需要排除的部门 ID；为空表示不排除
     * @return 是否冲突
     */
    boolean existsCode(String deptCode, Long excludeId);

    /**
     * 判断同一父部门下名称是否已存在。
     *
     * @param parentId  父部门 ID；根部门为 null
     * @param name      部门名称
     * @param excludeId 需要排除的部门 ID；为空表示不排除
     * @return 是否冲突
     */
    boolean existsSiblingName(Long parentId, String name, Long excludeId);

    /**
     * 统计直接子部门数量。
     *
     * @param id 部门 ID
     * @return 子部门数量
     */
    long countChildren(long id);

    /**
     * 统计关联用户数量。
     *
     * @param id 部门 ID
     * @return 关联用户数量
     */
    long countUsers(long id);

    /**
     * 查询部门及其未归档后代 ID。
     *
     * @param deptId 起始部门 ID
     * @return 部门 ID 列表
     */
    List<Long> findDeptIdsWithDescendants(long deptId);
}
