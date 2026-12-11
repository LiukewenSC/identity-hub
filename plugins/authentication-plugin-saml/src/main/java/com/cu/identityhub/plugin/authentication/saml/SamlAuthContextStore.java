package com.cu.identityhub.plugin.authentication.saml;

import java.util.Optional;

/**
 * SAML 协议上下文 Store：由插件 scoped cache 承载，短期状态不进入业务数据库。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface SamlAuthContextStore {

    void save(SamlAuthContext context);

    Optional<SamlAuthContext> findByState(String state);

    int consumeByState(String state);
}
