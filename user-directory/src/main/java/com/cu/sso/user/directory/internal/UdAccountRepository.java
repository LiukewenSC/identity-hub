package com.cu.sso.user.directory.internal;

import java.util.Optional;

/**
 * 用户账号仓储：user-directory 内部数据访问接口。
 *
 * @author kewen
 * @since 2026-12-06
 */
interface UdAccountRepository {

    Optional<UdAccount> findByUsername(String username);

    Optional<UdAccount> findByUuid(String uuid);

    Optional<UdAccount> findByEmail(String email);

    Optional<UdAccount> findByPhone(String phone);
}
