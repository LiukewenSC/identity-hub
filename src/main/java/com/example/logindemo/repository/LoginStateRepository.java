package com.example.logindemo.repository;

import com.example.logindemo.model.LoginStage;
import com.example.logindemo.model.LoginState;

import java.util.Optional;

/**
 * 登录态仓储：login_state 表的读写，findById 只返回未过期的登录态。
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface LoginStateRepository {

    /** 插入新的登录态。 */
    void save(LoginState state);

    /** 按 ID 查询未过期的登录态；不存在或已过期返回空 Optional。 */
    Optional<LoginState> findById(String loginStateId);

    /** 更新登录态的可变字段（created_at 不变）。 */
    void update(LoginState state);

    /** 仅当当前阶段仍为 expectedStage 时更新，返回受影响行数。 */
    int updateIfStage(LoginState state, LoginStage expectedStage);

    /** 物理删除登录态。 */
    void deleteById(String loginStateId);
}
