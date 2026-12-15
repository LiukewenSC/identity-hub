package com.cu.identityhub.host.userdirectory.internal.repository;

import com.cu.identityhub.host.userdirectory.DepartmentAssignment;
import com.cu.identityhub.host.userdirectory.UserDetail;
import com.cu.identityhub.host.userdirectory.UserSummary;

import java.util.List;
import java.util.Optional;

/**
 * 用户管理仓储：向业务层返回 DTO/BO 或基本类型，不返回 MyBatis 实体。
 *
 * @author kewen
 * @since 2026-12-09
 */
public interface UserManagementRepository {

    /**
     * 统计用户列表总数。
     *
     * @param criteria 查询条件
     * @return 总数
     */
    long countUsers(UserListQuery criteria);

    /**
     * 分页查询用户列表。
     *
     * @param criteria 查询条件
     * @param limit    每页条数
     * @param offset   偏移量
     * @return 用户列表项
     */
    List<UserSummary> findUsers(UserListQuery criteria, int limit, long offset);

    /**
     * 查询用户详情，包含部门关系和凭据状态。
     *
     * @param id 用户数字 ID
     * @return 用户详情；不存在时为空
     */
    Optional<UserDetail> findUserDetail(long id);

    /**
     * 插入账号行并返回自增主键。
     *
     * @param row 账号字段
     * @return 新用户数字 ID
     */
    long insertUser(UserCreateRow row);

    /**
     * 按 ID 更新用户资料。
     *
     * @param id  用户数字 ID
     * @param row 资料字段
     */
    void updateUserProfile(long id, UserProfileUpdate row);

    /**
     * 只更新一个用户状态字段。
     *
     * @param id     用户数字 ID
     * @param status 状态字段
     * @param value  新值
     */
    void updateStatus(long id, UserStatus status, boolean value);

    /**
     * 只更新头像文件引用一列（可为空表示清除）。
     *
     * @param id           用户数字 ID
     * @param avatarFileId 头像文件 ID，可为空
     * @param updateTime   更新时间，epoch 毫秒
     */
    void updateAvatarFileId(long id, Long avatarFileId, long updateTime);

    /**
     * 删除用户全部部门关系。
     *
     * @param userId 用户数字 ID
     */
    void deleteUserDepartments(long userId);

    /**
     * 插入一条用户部门关系。
     *
     * @param userId  用户数字 ID
     * @param deptId  部门数字 ID
     * @param primary 是否主部门
     * @param now     写入时间
     */
    void insertUserDepartment(long userId, long deptId, boolean primary, long now);

    /**
     * 判断唯一字段是否已被其他用户占用。
     *
     * @param field     唯一字段
     * @param value     字段值
     * @param excludeId 需要排除的用户 ID；为空表示不排除
     * @return 是否冲突
     */
    boolean existsByUniqueField(UserUniqueField field, String value, Long excludeId);

    /**
     * 查询用户的部门关系。
     *
     * @param userId 用户数字 ID
     * @return 部门关系列表
     */
    List<DepartmentAssignment> findDepartments(long userId);

    /**
     * 判断用户是否存在。
     *
     * @param id 用户数字 ID
     * @return 是否存在
     */
    boolean existsById(long id);
}
