package com.cu.identityhub.plugin.authentication.saml;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;

/**
 * SAML 协议上下文服务：生成不可预测的 RelayState 与 AuthnRequest ID。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SamlProtocolContextService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();

    /**
     * 为一次登录创建 SAML 协议上下文，RelayState 与 AuthnRequest ID 均来自加密随机源。
     *
     * @param traceId    宿主认证轨迹 ID
     * @param ttlSeconds 上下文有效期（秒）
     * @return 待持久化的协议上下文
     */
    public SamlAuthContext createContext(String traceId, long ttlSeconds) {
        long now = Instant.now().getEpochSecond();
        SamlAuthContext context = new SamlAuthContext();
        context.setTraceId(traceId);
        context.setState(randomValue());
        context.setRequestId("_" + randomValue());
        context.setCreatedAt(now);
        context.setExpiresAt(now + ttlSeconds);
        return context;
    }

    /** XML ID 必须是非空 NCName；以下划线开头并只使用 Base64URL 字符可满足要求。 */
    public String newRequestId() {
        return "_" + randomValue();
    }

    public String newRelayState() {
        return randomValue();
    }

    private String randomValue() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return URL_ENCODER.encodeToString(bytes);
    }
}
