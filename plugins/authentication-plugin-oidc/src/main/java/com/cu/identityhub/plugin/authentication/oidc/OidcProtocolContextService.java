package com.cu.identityhub.plugin.authentication.oidc;

import com.cu.identityhub.plugin.authentication.oidc.OidcAuthContext;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;

/**
 * OIDC 协议上下文服务：生成 state、nonce、PKCE verifier 与 S256 challenge。
 *
 * @author kewen
 * @since 2026-12-05
 */
public class OidcProtocolContextService {

    /** 生成不可预测的协议随机值。 */
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /** Base64URL 编码器，输出不带填充符。 */
    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();

    /** 为指定 trace 创建带有效期的 OIDC 协议上下文。 */
    public OidcAuthContext createContext(String traceId, long ttlSeconds) {
        long now = Instant.now().getEpochSecond();
        OidcAuthContext context = new OidcAuthContext();
        context.setTraceId(traceId);
        context.setState(randomValue());
        context.setNonce(randomValue());
        context.setCodeVerifier(randomValue());
        context.setCreatedAt(now);
        context.setExpiresAt(now + ttlSeconds);
        return context;
    }

    /**
     * 按 RFC 7636 计算 PKCE S256 challenge。
     *
     * @throws IllegalStateException 运行环境不提供 SHA-256 时抛出
     */
    public String codeChallenge(String codeVerifier) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(codeVerifier.getBytes(StandardCharsets.US_ASCII));
            return URL_ENCODER.encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /** 生成 32 字节随机数的 Base64URL 文本。 */
    private String randomValue() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return URL_ENCODER.encodeToString(bytes);
    }
}
