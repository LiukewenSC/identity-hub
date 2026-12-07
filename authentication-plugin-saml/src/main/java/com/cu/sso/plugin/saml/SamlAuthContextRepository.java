package com.cu.sso.plugin.saml;

import java.util.Optional;

/**
 * SAML 协议上下文仓储：插件私有状态，由插件自行建表与消费。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface SamlAuthContextRepository {

    void initializeSchema();

    void save(SamlAuthContext context);

    Optional<SamlAuthContext> findByState(String state);

    int consumeByState(String state);

    void deleteByTraceId(String traceId);
}
