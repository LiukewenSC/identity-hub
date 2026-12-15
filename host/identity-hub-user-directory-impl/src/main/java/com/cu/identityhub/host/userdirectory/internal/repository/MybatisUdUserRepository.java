package com.cu.identityhub.host.userdirectory.internal.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cu.identityhub.host.userdirectory.internal.UdUser;
import com.cu.identityhub.host.userdirectory.internal.entity.UdUserEntity;
import com.cu.identityhub.host.userdirectory.internal.mapper.UdUserMapper;

import java.util.Optional;

/**
 * 用户账号仓储的 MyBatis-Plus 实现：实体只在本类内部使用，
 * 向上只返回 UdUser 领域对象。
 *
 * @author kewen
 * @since 2026-12-06
 */
public final class MybatisUdUserRepository implements UdUserRepository {

    /** 用户 Mapper。 */
    private final UdUserMapper mapper;

    public MybatisUdUserRepository(UdUserMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<UdUser> findById(long id) {
        return Optional.ofNullable(mapper.selectById(id)).map(this::toDomain);
    }

    @Override
    public Optional<UdUser> findByEmployeeNo(String employeeNo) {
        return queryOne(Wrappers.<UdUserEntity>lambdaQuery()
                .eq(UdUserEntity::getEmployeeNo, employeeNo), employeeNo);
    }

    @Override
    public Optional<UdUser> findByUsername(String username) {
        return queryOne(Wrappers.<UdUserEntity>lambdaQuery()
                .eq(UdUserEntity::getUsername, username), username);
    }

    @Override
    public Optional<UdUser> findByEmail(String email) {
        return queryOne(Wrappers.<UdUserEntity>lambdaQuery()
                .eq(UdUserEntity::getEmail, email), email);
    }

    @Override
    public Optional<UdUser> findByPhone(String phone) {
        return queryOne(Wrappers.<UdUserEntity>lambdaQuery()
                .eq(UdUserEntity::getPhone, phone), phone);
    }

    private Optional<UdUser> queryOne(LambdaQueryWrapper<UdUserEntity> query, String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(mapper.selectOne(query)).map(this::toDomain);
    }

    private UdUser toDomain(UdUserEntity entity) {
        return new UdUser(
                entity.getId(),
                entity.getEmployeeNo(),
                entity.getUsername(),
                entity.getName(),
                entity.getNickName(),
                entity.getEmail(),
                entity.getPhone(),
                entity.isEnabled(),
                entity.isLocked(),
                entity.isArchived(),
                entity.getAvatarFileId());
    }
}
