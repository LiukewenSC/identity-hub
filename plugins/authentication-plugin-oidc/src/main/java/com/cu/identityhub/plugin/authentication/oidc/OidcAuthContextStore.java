package com.cu.identityhub.plugin.authentication.oidc;

import java.util.Optional;

/**
 * OIDC 协议上下文 Store：由插件 scoped cache 承载，短期状态不进入业务数据库。
 *
 * @author kewen
 * @since 2026-12-05
 */
public interface OidcAuthContextStore {

    /** 保存一次 OIDC 认证的 state、nonce 与 PKCE 上下文。 */
    void save(OidcAuthContext context);

    /** 按 state 查询未过期上下文。 */
    Optional<OidcAuthContext> findByState(String state);

    /** 原子删除未过期上下文，返回 1 表示消费成功，用于防止重放。 */
    int consumeByState(String state);
}
