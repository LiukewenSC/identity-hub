package com.cu.identityhub.kernel.internalclient;

import java.util.Optional;

/**
 * 内部应用登录客户端契约：管理端与用户端作为机密客户端，经本机 OIDC 端点回环换码并验签
 * `id_token`，校验通过后建立端内会话。
 *
 * @author kewen
 * @since 2026-12-11
 */
public interface InternalAppLoginClient {

    /**
     * 以授权码换取令牌并验签后建立端内会话。
     *
     * @param end           内部应用端（管理端/用户端）
     * @param code          授权码
     * @param redirectUri   回调地址
     * @param nonce         期望 nonce
     * @param state         期望 state
     * @param expectedState 期望 state 值
     * @return 建立的端内会话与跳转地址
     */
    ExchangeResult exchange(InternalAppEnd end, String code, String redirectUri,
                            String nonce, String state, String expectedState);

    /**
     * 按端内会话 ID 查询有效会话。
     *
     * @param end       内部应用端
     * @param sessionId 端内会话 ID
     * @return 会话；不存在或已过期时返回空
     */
    Optional<InternalAppSession> validateSession(InternalAppEnd end, String sessionId);

    /**
     * 注销端内会话。
     *
     * @param end       内部应用端
     * @param sessionId 端内会话 ID
     */
    void revoke(InternalAppEnd end, String sessionId);
}
