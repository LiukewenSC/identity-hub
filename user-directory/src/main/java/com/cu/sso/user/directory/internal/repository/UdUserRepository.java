package com.cu.sso.user.directory.internal.repository;

import com.cu.sso.user.directory.internal.UdUser;

import java.util.Optional;

/**
 * 用户账号仓储：返回内部领域对象，不向业务层暴露 MyBatis 实体。
 *
 * @author kewen
 * @since 2026-12-06
 */
public interface UdUserRepository {

    Optional<UdUser> findById(long id);

    Optional<UdUser> findByEmployeeNo(String employeeNo);

    Optional<UdUser> findByUsername(String username);

    Optional<UdUser> findByEmail(String email);

    Optional<UdUser> findByPhone(String phone);
}
