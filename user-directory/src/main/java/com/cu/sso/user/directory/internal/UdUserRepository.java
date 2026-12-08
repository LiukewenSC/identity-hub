package com.cu.sso.user.directory.internal;

import java.util.Optional;

/**
 * 用户账号仓储：user-directory 内部数据访问接口。
 *
 * @author kewen
 * @since 2026-12-06
 */
interface UdUserRepository {

    Optional<UdUser> findById(long id);

    Optional<UdUser> findByEmployeeNo(String employeeNo);

    Optional<UdUser> findByUsername(String username);

    Optional<UdUser> findByEmail(String email);

    Optional<UdUser> findByPhone(String phone);
}
