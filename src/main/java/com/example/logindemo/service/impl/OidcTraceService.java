package com.example.logindemo.service.impl;

import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import com.example.logindemo.model.AuthTrace;
import com.example.logindemo.model.OidcAuthContext;
import com.example.logindemo.model.UdAccount;
import com.example.logindemo.repository.AuthTraceRepository;
import com.example.logindemo.repository.OidcAuthContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * OIDC 认证轨迹回填服务：在事务内更新 trace 并一次性消费协议上下文。
 *
 * @author kewen
 * @since 2026-12-05
 */
@Service
public class OidcTraceService {

    /** 认证轨迹仓储。 */
    private final AuthTraceRepository authTraceRepository;

    /** OIDC 协议上下文仓储。 */
    private final OidcAuthContextRepository oidcAuthContextRepository;

    public OidcTraceService(AuthTraceRepository authTraceRepository,
                            OidcAuthContextRepository oidcAuthContextRepository) {
        this.authTraceRepository = authTraceRepository;
        this.oidcAuthContextRepository = oidcAuthContextRepository;
    }

    /** 条件更新 trace 为认证成功，并在同一事务中删除 state 上下文。 */
    @Transactional
    public AuthTrace markAuthenticated(OidcAuthContext context, AuthTrace trace,
                                       UdAccount account, String sub, String displayName) {
        int updated = authTraceRepository.updateAuthResult(
                trace.getTraceId(), account.getUsername(), account.getUuid(),
                displayName, sub, true);
        if (updated != 1) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_FAILED);
        }
        int consumed = oidcAuthContextRepository.consumeByState(context.getState());
        if (consumed != 1) {
            throw new BusinessException(ErrorCode.OIDC_INVALID_STATE);
        }
        return trace;
    }
}
