package com.example.logindemo.repository;

import com.example.logindemo.model.UdAccount;

import java.util.Optional;

/**
 * 用户账号仓储：ud_account 表查询与密码更新。
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface UdAccountRepository {

    /** 按用户名查询账号；不存在返回空 Optional。 */
    Optional<UdAccount> findByUsername(String username);

    /** 按 UUID 查询账号；不存在返回空 Optional。 */
    Optional<UdAccount> findByUuid(String uuid);

    /** 按邮箱查询账号；不存在返回空 Optional。 */
    Optional<UdAccount> findByEmail(String email);

    /** 按手机号查询账号；不存在返回空 Optional。 */
    Optional<UdAccount> findByPhone(String phone);

    /** 更新密码哈希；返回受影响行数（0 表示账号不存在）。 */
    int updatePasswordHash(String uuid, String newHash);
}
