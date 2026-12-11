package com.cu.identityhub.kernel.login.store;

import com.cu.identityhub.core.cache.Cache;
import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.cache.CacheKeyFactory;
import com.cu.identityhub.cache.PrefixedCache;
import com.cu.identityhub.kernel.login.domain.LoginState;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;

/**
 * 登录态缓存 Store：集中管理 key、绝对 TTL 与 revision CAS。
 *
 * @author kewen
 * @since 2026-12-08
 */
@Component
public class LoginStateStore {

    /** 绑定 sso:login-state 命名空间的缓存视图。 */
    private final PrefixedCache cache;

    /**
     * 构造登录态 Store。
     *
     * @param cache 底层缓存
     * @param keyFactory key 工厂
     */
    public LoginStateStore(Cache cache, CacheKeyFactory keyFactory) {
        this.cache = keyFactory.scoped(cache, "sso", "login-state", "0", "v1");
    }

    /**
     * 写入登录态。
     *
     * @param state 登录态
     */
    public void save(LoginState state) {
        cache.put(state.getLoginStateId(), state, Instant.ofEpochSecond(state.getExpiresAt()));
    }

    /**
     * 按 ID 查询登录态。
     *
     * @param loginStateId 登录态 ID
     * @return 登录态及 revision；不存在或已过期时返回空
     */
    public Optional<CacheEntry<LoginState>> findById(String loginStateId) {
        return cache.get(loginStateId, LoginState.class);
    }

    /**
     * 仅当 revision 匹配时替换登录态。
     *
     * <p>revision 必须来自 {@link #findById(String)} 返回的 {@link CacheEntry#revision()}；
     * 替换成功后旧 revision 立即失效。返回 false 表示登录态不存在、已过期或已被其他请求修改。</p>
     *
     * @param state 新登录态
     * @param revision 期望的 revision
     * @return 替换成功返回 true；登录态不存在、已过期或 revision 不匹配返回 false
     */
    public boolean replace(LoginState state, String revision) {
        return cache.replace(state.getLoginStateId(), revision, state,
                Instant.ofEpochSecond(state.getExpiresAt()));
    }

    /**
     * 删除登录态。
     *
     * @param loginStateId 登录态 ID
     */
    public void deleteById(String loginStateId) {
        cache.delete(loginStateId);
    }
}
