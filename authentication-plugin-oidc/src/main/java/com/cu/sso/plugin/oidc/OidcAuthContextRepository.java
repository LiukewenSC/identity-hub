package com.cu.sso.plugin.oidc;

import com.cu.sso.plugin.oidc.OidcAuthContext;

import java.util.Optional;

/**
 * OIDC 协议上下文仓储。
 *
 * @author kewen
 * @since 2026-12-05
 */
public interface OidcAuthContextRepository {

    /** 建立插件私有的协议上下文表与索引。 */
    void initializeSchema();

    /** 保存一次 OIDC 认证的 state、nonce 与 PKCE 上下文。 */
    void save(OidcAuthContext context);

    /** 按 state 查询未过期上下文。 */
    Optional<OidcAuthContext> findByState(String state);

    /** 原子删除未过期上下文，返回受影响行数用于防止重放。 */
    int consumeByState(String state);

    /** 按 traceId 删除上下文，用于流程清理。 */
    void deleteByTraceId(String traceId);
}
