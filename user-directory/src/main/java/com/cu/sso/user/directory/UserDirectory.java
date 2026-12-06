package com.cu.sso.user.directory;

import java.util.Optional;

/**
 * 用户身份目录：按稳定标识查询本地用户身份与账号状态。
 * 所有用户数据读取必须经过该接口，调用方不得直接访问用户账号表。
 *
 * @author kewen
 * @since 2026-12-06
 */
public interface UserDirectory {

    /** 按用户名查询用户；不存在返回空。 */
    Optional<UserAccountView> findByUsername(String username);

    /** 按用户 UUID 查询用户；不存在返回空。 */
    Optional<UserAccountView> findByUuid(String uuid);

    /** 按邮箱查询用户；不存在返回空。 */
    Optional<UserAccountView> findByEmail(String email);

    /** 按手机号查询用户；不存在返回空。 */
    Optional<UserAccountView> findByPhone(String phone);
}
