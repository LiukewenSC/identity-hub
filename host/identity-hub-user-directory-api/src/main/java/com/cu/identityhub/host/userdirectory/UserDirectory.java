package com.cu.identityhub.host.userdirectory;

import java.util.Optional;

/**
 * 用户身份目录：按稳定标识查询本地用户身份与账号状态。
 * 所有用户数据读取必须经过该接口，调用方不得直接访问用户账号表。
 *
 * @author kewen
 * @since 2026-12-06
 */
public interface UserDirectory {

    /** 按用户数字 ID 查询用户；不存在返回空。 */
    Optional<UserView> findById(long id);

    /** 按工号查询用户；不存在返回空。 */
    Optional<UserView> findByEmployeeNo(String employeeNo);

    /** 按用户名查询用户；不存在返回空。 */
    Optional<UserView> findByUsername(String username);

    /** 按邮箱查询用户；不存在返回空。 */
    Optional<UserView> findByEmail(String email);

    /** 按手机号查询用户；不存在返回空。 */
    Optional<UserView> findByPhone(String phone);
}
