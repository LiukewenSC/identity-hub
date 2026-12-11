package com.cu.identityhub.host.userdirectory.internal.repository;

import com.cu.identityhub.host.userdirectory.internal.UdUser;

import java.util.Optional;

/**
 * 用户账号仓储：返回内部领域对象，不向业务层暴露 MyBatis 实体。
 *
 * @author kewen
 * @since 2026-12-06
 */
public interface UdUserRepository {

    /**
     * 按数字 ID 查询用户。
     *
     * @param id 用户数字 ID
     * @return 用户领域对象；不存在时为空
     */
    Optional<UdUser> findById(long id);

    /**
     * 按工号查询用户。
     *
     * @param employeeNo 工号
     * @return 用户领域对象；不存在时为空
     */
    Optional<UdUser> findByEmployeeNo(String employeeNo);

    /**
     * 按用户名查询用户。
     *
     * @param username 用户名
     * @return 用户领域对象；不存在时为空
     */
    Optional<UdUser> findByUsername(String username);

    /**
     * 按邮箱查询用户。
     *
     * @param email 邮箱
     * @return 用户领域对象；不存在时为空
     */
    Optional<UdUser> findByEmail(String email);

    /**
     * 按手机号查询用户。
     *
     * @param phone 手机号
     * @return 用户领域对象；不存在时为空
     */
    Optional<UdUser> findByPhone(String phone);
}
