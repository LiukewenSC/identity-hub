package com.cu.identityhub.kernel.login.domain;

/**
 * 登录态及其缓存 revision：服务层用 revision 做 CAS，避免并发覆盖。
 *
 * @param state 登录态值
 * @param revision 缓存条目版本
 * @author kewen
 * @since 2026-12-08
 */
public record LoginStateContext(LoginState state, String revision) {
}
