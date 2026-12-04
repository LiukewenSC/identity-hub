package com.example.logindemo.service.impl;

import com.example.logindemo.config.AppProperties;
import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import com.example.logindemo.model.OAuthApplication;
import com.example.logindemo.model.OAuthCode;
import com.example.logindemo.model.UdAccount;
import com.example.logindemo.repository.OAuthApplicationRepository;
import com.example.logindemo.repository.OAuthCodeRepository;
import com.example.logindemo.repository.UdAccountRepository;
import com.example.logindemo.service.OAuthService;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * OAuth2 端点服务实现：授权码换取 Access Token、用 Access Token 获取用户声明。
 * Access Token 保存在进程内内存中，应用重启即失效。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Service
public class OAuthServiceImpl implements OAuthService {

    /** OAuth2 应用仓储，用于校验 client_id/client_secret。 */
    private final OAuthApplicationRepository oAuthApplicationRepository;

    /** 授权码仓储，用于原子消费授权码。 */
    private final OAuthCodeRepository oAuthCodeRepository;

    /** 用户账号仓储，用于生成用户信息声明。 */
    private final UdAccountRepository udAccountRepository;

    /** 应用配置，提供 Access Token TTL。 */
    private final AppProperties appProperties;

    /** 内存 Access Token 存储：token -> token 信息。 */
    private final ConcurrentHashMap<String, AccessTokenInfo> tokenStore = new ConcurrentHashMap<>();

    public OAuthServiceImpl(OAuthApplicationRepository oAuthApplicationRepository,
                            OAuthCodeRepository oAuthCodeRepository,
                            UdAccountRepository udAccountRepository,
                            AppProperties appProperties) {
        this.oAuthApplicationRepository = oAuthApplicationRepository;
        this.oAuthCodeRepository = oAuthCodeRepository;
        this.udAccountRepository = udAccountRepository;
        this.appProperties = appProperties;
    }

    /** 仅支持 authorization_code：先校验客户端密钥，再原子消费授权码并比对 client_id/redirect_uri。 */
    @Override
    public Map<String, Object> exchangeToken(String grantType, String code,
                                              String clientId, String clientSecret, String redirectUri) {
        if (!"authorization_code".equals(grantType)) {
            throw new BusinessException(ErrorCode.UNSUPPORTED_GRANT_TYPE, "Only authorization_code is supported");
        }
        if (clientId == null || clientSecret == null) {
            throw new BusinessException(ErrorCode.INVALID_CLIENT, "client_id and client_secret are required");
        }

        // 先认证客户端，避免未授权请求消耗掉合法用户尚未使用的授权码。
        OAuthApplication app = oAuthApplicationRepository.findByClientId(clientId)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_CLIENT, "Unknown client_id"));
        if (!app.getClientSecret().equals(clientSecret)) {
            throw new BusinessException(ErrorCode.INVALID_CLIENT, "Invalid client_secret");
        }

        // 授权码一次性使用：消费成功后才继续绑定校验与 token 签发。
        Optional<OAuthCode> codeOpt = oAuthCodeRepository.consumeCode(code);
        if (codeOpt.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_GRANT, "Invalid, expired, or already used authorization code");
        }

        OAuthCode oAuthCode = codeOpt.get();

        // 授权码必须由同一 client_id 使用，防止跨客户端兑换。
        if (!clientId.equals(oAuthCode.getClientId())) {
            throw new BusinessException(ErrorCode.INVALID_GRANT, "Code was issued to a different client");
        }

        // 请求携带 redirect_uri 时必须与授权时完全一致；不传时沿用授权码记录。
        if (redirectUri != null && !redirectUri.equals(oAuthCode.getRedirectUri())) {
            throw new BusinessException(ErrorCode.INVALID_GRANT, "redirect_uri mismatch");
        }

        // token 只保存在当前进程内，并把授权码对应的用户与客户端关联起来。
        String accessToken = "AT_" + UUID.randomUUID().toString().replace("-", "");
        long now = Instant.now().getEpochSecond();

        AccessTokenInfo tokenInfo = new AccessTokenInfo();
        tokenInfo.udAccountUuid = oAuthCode.getUdAccountUuid();
        tokenInfo.clientId = clientId;
        tokenInfo.createdAt = now;
        tokenInfo.expiresAt = now + appProperties.getAccessTokenTtlSeconds();
        tokenStore.put(accessToken, tokenInfo);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("access_token", accessToken);
        result.put("token_type", "Bearer");
        result.put("expires_in", appProperties.getAccessTokenTtlSeconds());
        return result;
    }

    /** 校验 token 存在且未过期，加载用户并返回 OIDC 风格声明；过期 token 会被移除。 */
    @Override
    public Map<String, Object> getUserInfo(String accessToken) {
        AccessTokenInfo tokenInfo = tokenStore.get(accessToken);
        if (tokenInfo == null) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN, "Access token not found or expired");
        }
        if (tokenInfo.expiresAt < Instant.now().getEpochSecond()) {
            // 查询时顺手清除过期 token，后续相同 token 会直接命中不存在分支。
            tokenStore.remove(accessToken);
            throw new BusinessException(ErrorCode.INVALID_TOKEN, "Access token expired");
        }

        // 用户可能在 token 有效期内被删除，因此每次查询都重新加载账号。
        UdAccount account = udAccountRepository.findByUuid(tokenInfo.udAccountUuid)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_TOKEN, "User not found"));

        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", account.getUuid());
        claims.put("preferred_username", account.getUsername());
        claims.put("name", account.getDisplayName());
        claims.put("email", account.getEmail());
        claims.put("phone_number", account.getPhone());
        return claims;
    }

    /** 内存中的 Access Token 元数据。 */
    static class AccessTokenInfo {

        /** token 对应的用户 UUID。 */
        String udAccountUuid;

        /** 签发 token 的 OAuth2 客户端 ID。 */
        String clientId;

        /** 签发时间（epoch 秒）。 */
        long createdAt;

        /** 过期时间（epoch 秒），由 AppProperties.accessTokenTtlSeconds 计算。 */
        long expiresAt;
    }
}
