package com.cu.identityhub.host.userdirectory.internal.repository;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.cu.identityhub.host.userdirectory.DepartmentAssignment;
import com.cu.identityhub.host.userdirectory.UserDetail;
import com.cu.identityhub.host.userdirectory.UserSummary;
import com.cu.identityhub.host.userdirectory.internal.entity.UdUserCredentialEntity;
import com.cu.identityhub.host.userdirectory.internal.entity.UdUserDeptEntity;
import com.cu.identityhub.host.userdirectory.internal.entity.UdUserEntity;
import com.cu.identityhub.host.userdirectory.internal.mapper.UserSummaryRow;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserCredentialMapper;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserDeptMapper;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 用户管理仓储的 MyBatis-Plus 实现：实体和 Mapper 结果行只在本类内部使用，
 * 向上返回 UserSummary、UserDetail、DepartmentAssignment 等 DTO/BO。
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class MybatisUserManagementRepository implements UserManagementRepository {

    /** 用户 Mapper。 */
    private final UdUserMapper userMapper;

    /** 凭据 Mapper。 */
    private final UdUserCredentialMapper credentialMapper;

    /** 用户部门关系 Mapper。 */
    private final UdUserDeptMapper userDeptMapper;

    public MybatisUserManagementRepository(UdUserMapper userMapper,
                                           UdUserCredentialMapper credentialMapper,
                                           UdUserDeptMapper userDeptMapper) {
        this.userMapper = userMapper;
        this.credentialMapper = credentialMapper;
        this.userDeptMapper = userDeptMapper;
    }

    @Override
    public long countUsers(UserListQuery criteria) {
        return userMapper.countUsers(criteria.keywordPattern(), criteria.deptIds(), criteria.primaryOnly(),
                criteria.enabled(), criteria.locked(), criteria.archived());
    }

    @Override
    public List<UserSummary> findUsers(UserListQuery criteria, int limit, long offset) {
        return userMapper.listUsers(criteria.keywordPattern(), criteria.deptIds(), criteria.primaryOnly(),
                        criteria.enabled(), criteria.locked(), criteria.archived(), limit, offset)
                .stream()
                .map(this::toSummary)
                .toList();
    }

    @Override
    public Optional<UserDetail> findUserDetail(long id) {
        UdUserEntity user = userMapper.selectById(id);
        if (user == null) {
            return Optional.empty();
        }
        UdUserCredentialEntity credential = credentialMapper.selectOne(
                Wrappers.<UdUserCredentialEntity>lambdaQuery()
                        .eq(UdUserCredentialEntity::getUserId, id));
        return Optional.of(new UserDetail(
                user.getId(),
                user.getEmployeeNo(),
                user.getUsername(),
                user.getName(),
                user.getNickName(),
                displayName(user.getName(), user.getNickName(), user.getUsername()),
                user.getEmail(),
                user.getPhone(),
                user.getGender(),
                user.isEnabled(),
                user.isLocked(),
                user.isArchived(),
                findDepartments(id),
                credential != null && credential.getPassword() != null && !credential.getPassword().isBlank(),
                credential != null && credential.isEnabled(),
                credential == null ? null : credential.getPasswordExpiredTime(),
                credential == null ? null : credential.getAccountLockedDeadline(),
                user.getCreateTime(),
                user.getUpdateTime(),
                user.getAvatarFileId(),
                Map.of()));
    }

    @Override
    public long insertUser(UserCreateRow row) {
        UdUserEntity entity = new UdUserEntity();
        entity.setEmployeeNo(row.employeeNo());
        entity.setUsername(row.username());
        entity.setName(row.name());
        entity.setNickName(row.nickName());
        entity.setEmail(row.email());
        entity.setPhone(row.phone());
        entity.setGender(row.gender());
        entity.setEnabled(row.enabled());
        entity.setLocked(false);
        entity.setArchived(false);
        entity.setCreateTime(row.createTime());
        entity.setUpdateTime(row.updateTime());
        userMapper.insert(entity);
        return entity.getId();
    }

    @Override
    public void updateUserProfile(long id, UserProfileUpdate row) {
        userMapper.update(null, Wrappers.<UdUserEntity>lambdaUpdate()
                .eq(UdUserEntity::getId, id)
                .set(UdUserEntity::getUsername, row.username())
                .set(UdUserEntity::getName, row.name())
                .set(UdUserEntity::getNickName, row.nickName())
                .set(UdUserEntity::getEmail, row.email())
                .set(UdUserEntity::getPhone, row.phone())
                .set(UdUserEntity::getGender, row.gender())
                .set(UdUserEntity::getUpdateTime, row.updateTime()));
    }

    @Override
    public void updateStatus(long id, UserStatus status, boolean value) {
        LambdaUpdateWrapper<UdUserEntity> update = Wrappers.<UdUserEntity>lambdaUpdate()
                .eq(UdUserEntity::getId, id);
        switch (status) {
            case ENABLED -> update.set(UdUserEntity::isEnabled, value);
            case LOCKED -> update.set(UdUserEntity::isLocked, value);
            case ARCHIVED -> update.set(UdUserEntity::isArchived, value);
        }
        update.set(UdUserEntity::getUpdateTime, Instant.now().toEpochMilli());
        userMapper.update(null, update);
    }

    /** 只更新头像引用列，不触碰资料整体替换的其他列。 */
    @Override
    public void updateAvatarFileId(long id, Long avatarFileId, long updateTime) {
        userMapper.update(null, Wrappers.<UdUserEntity>lambdaUpdate()
                .eq(UdUserEntity::getId, id)
                .set(UdUserEntity::getAvatarFileId, avatarFileId)
                .set(UdUserEntity::getUpdateTime, updateTime));
    }

    @Override
    public void deleteUserDepartments(long userId) {
        userDeptMapper.delete(Wrappers.<UdUserDeptEntity>lambdaQuery()
                .eq(UdUserDeptEntity::getUserId, userId));
    }

    @Override
    public void insertUserDepartment(long userId, long deptId, boolean primary, long now) {
        UdUserDeptEntity entity = new UdUserDeptEntity();
        entity.setUserId(userId);
        entity.setDeptId(deptId);
        entity.setPrimaryAssignment(primary);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        userDeptMapper.insert(entity);
    }

    @Override
    public boolean existsByUniqueField(UserUniqueField field, String value, Long excludeId) {
        SFunction<UdUserEntity, ?> column = switch (field) {
            case EMPLOYEE_NO -> UdUserEntity::getEmployeeNo;
            case USERNAME -> UdUserEntity::getUsername;
            case EMAIL -> UdUserEntity::getEmail;
            case PHONE -> UdUserEntity::getPhone;
        };
        return userMapper.selectCount(Wrappers.<UdUserEntity>lambdaQuery()
                .eq(column, value)
                .ne(excludeId != null, UdUserEntity::getId, excludeId)) > 0;
    }

    @Override
    public List<DepartmentAssignment> findDepartments(long userId) {
        return userDeptMapper.findAssignments(userId).stream()
                .map(row -> new DepartmentAssignment(
                        row.getId(),
                        row.getDeptCode(),
                        row.getDeptName(),
                        row.isPrimaryFlag()))
                .toList();
    }

    @Override
    public boolean existsById(long id) {
        return userMapper.selectById(id) != null;
    }

    private UserSummary toSummary(UserSummaryRow row) {
        return new UserSummary(
                row.getId(),
                row.getEmployeeNo(),
                row.getUsername(),
                row.getName(),
                row.getNickName(),
                displayName(row.getName(), row.getNickName(), row.getUsername()),
                row.getEmail(),
                row.getPhone(),
                row.getGender(),
                row.isEnabled(),
                row.isLocked(),
                row.isArchived(),
                row.getPrimaryDeptId(),
                row.getPrimaryDeptCode(),
                row.getPrimaryDeptName(),
                row.getPartTimeCount(),
                row.getAvatarFileId());
    }

    private String displayName(String name, String nickName, String username) {
        if (nickName != null && !nickName.isBlank()) {
            return nickName;
        }
        if (name != null && !name.isBlank()) {
            return name;
        }
        return username;
    }
}
