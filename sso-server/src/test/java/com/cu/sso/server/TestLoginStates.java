package com.cu.sso.server;

import com.cu.sso.core.cache.CacheEntry;
import com.cu.sso.server.login.domain.LoginState;
import com.cu.sso.server.login.domain.LoginStateContext;
import com.cu.sso.server.login.store.LoginStateStore;

/**
 * 测试辅助：从缓存 Store 加载登录态与 revision。
 *
 * @author kewen
 * @since 2026-12-08
 */
public final class TestLoginStates {

    private TestLoginStates() {
    }

    public static LoginState state(LoginStateStore store, String loginStateId) {
        return store.findById(loginStateId).orElseThrow().value();
    }

    public static LoginStateContext context(LoginStateStore store, String loginStateId) {
        CacheEntry<LoginState> entry = store.findById(loginStateId).orElseThrow();
        return new LoginStateContext(entry.value(), entry.revision());
    }
}
