package com.cu.sso.server;

import com.cu.sso.core.cache.CacheEntry;
import com.cu.sso.server.model.AuthTrace;
import com.cu.sso.server.model.TraceStatus;
import com.cu.sso.server.store.AuthTraceStore;

/**
 * 测试辅助：把认证轨迹标记为已认证。
 *
 * @author kewen
 * @since 2026-12-08
 */
public final class TestAuthTraces {

    private TestAuthTraces() {
    }

    public static void markAuthenticated(AuthTraceStore store, String traceId, String username,
                                         long userId, String displayName, String openId) {
        CacheEntry<AuthTrace> entry = store.findById(traceId).orElseThrow();
        AuthTrace trace = entry.value();
        trace.setUsername(username);
        trace.setUserId(userId);
        trace.setDisplayName(displayName);
        trace.setOpenId(openId);
        trace.setAuthSuccess(true);
        trace.setStatus(TraceStatus.AUTHENTICATED);
        if (!store.replace(trace, entry.revision())) {
            throw new IllegalStateException("Failed to mark trace authenticated: " + traceId);
        }
    }
}
