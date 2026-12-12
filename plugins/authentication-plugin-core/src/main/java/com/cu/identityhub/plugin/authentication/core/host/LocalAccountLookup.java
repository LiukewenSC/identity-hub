package com.cu.identityhub.plugin.authentication.core.host;

import com.cu.identityhub.plugin.authentication.core.model.LocalAccountView;
import java.util.Optional;

/**
 * 宿主提供的本地账号查找回调：插件按用户名、邮箱或手机号定位本地账号并判断账号状态，
 * 不得借此获得密码哈希等凭据材料。
 *
 * @author kewen
 * @since 2026-12-11
 */
public interface LocalAccountLookup {

    /**
     * 按登录用户名查找本地账号。
     *
     * @param username 登录用户名
     * @return 账号视图；未命中返回空
     */
    Optional<LocalAccountView> findByUsername(String username);

    /**
     * 按邮箱查找本地账号。
     *
     * @param email 邮箱
     * @return 账号视图；未命中返回空
     */
    Optional<LocalAccountView> findByEmail(String email);

    /**
     * 按手机号查找本地账号。
     *
     * @param phone 手机号
     * @return 账号视图；未命中返回空
     */
    Optional<LocalAccountView> findByPhone(String phone);

    /**
     * 按用户数字 ID 查找本地账号。
     * 第二步认证时插件需要依据轨迹携带的预期身份取得绑定联系方式，
     * 因此按已知的数字 ID 反查，而不是再要求用户输入地址；
     * 与按地址查询一样，该视图不含口令散列。
     *
     * @param userId 用户数字 ID
     * @return 账号视图；未命中返回空
     */
    Optional<LocalAccountView> findById(long userId);
}
