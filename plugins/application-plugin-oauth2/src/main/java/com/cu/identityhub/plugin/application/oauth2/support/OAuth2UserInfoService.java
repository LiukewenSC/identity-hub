package com.cu.identityhub.plugin.application.oauth2.support;

import com.cu.identityhub.plugin.application.core.host.ApplicationUserDirectory;
import com.cu.identityhub.plugin.application.core.model.ApplicationUserView;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * OAuth2/OIDC userinfo 共享逻辑：校验 Bearer token 并生成用户声明。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class OAuth2UserInfoService {

    /** 授权码/token 私有状态支持。 */
    private final OAuth2ProtocolSupport protocolSupport;

    /** 应用插件用户目录。 */
    private final ApplicationUserDirectory applicationUserDirectory;

    public OAuth2UserInfoService(OAuth2ProtocolSupport protocolSupport,
                                 ApplicationUserDirectory applicationUserDirectory) {
        this.protocolSupport = protocolSupport;
        this.applicationUserDirectory = applicationUserDirectory;
    }

    /**
     * 查询用户声明；token 缺失、过期或用户不存在时返回 401。
     *
     * @throws OAuth2EndpointException token 无效或对应用户不存在时抛出
     */
    public Map<String, Object> userInfo(String applicationPluginId, String authorizationHeader) {
        String token = bearerToken(authorizationHeader);
        if (token == null) {
            throw new OAuth2EndpointException("invalid_token", "Missing or invalid Bearer token", 401);
        }
        OAuth2AccessToken accessToken = protocolSupport.findValidAccessToken(token, applicationPluginId)
                .orElseThrow(() -> new OAuth2EndpointException(
                        "invalid_token", "Access token not found or expired", 401));
        ApplicationUserView user = applicationUserDirectory.findByUserId(accessToken.getUserId())
                .orElseThrow(() -> new OAuth2EndpointException("invalid_token", "User not found", 401));

        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", user.employeeNo());
        claims.put("employee_no", user.employeeNo());
        claims.put("dept_code", user.primaryDeptCode());
        claims.put("dept_codes", user.deptCodes());
        claims.put("preferred_username", user.username());
        claims.put("name", user.displayName());
        claims.put("email", user.email());
        claims.put("phone_number", user.phone());
        // 按 token 已授予 scope 过滤（映射表唯一定义在 OAuth2ScopeSupport）：
        // 存量空 scope token 除 sub 外全部剔除，失败关闭不放行全量声明。
        claims.entrySet().removeIf(entry ->
                !OAuth2ScopeSupport.isClaimGranted(accessToken.getScope(), entry.getKey()));
        return claims;
    }

    /** 从 Authorization 头提取 Bearer token；格式不符返回 null。 */
    private String bearerToken(String authorizationHeader) {
        // 认证方案名大小写不敏感（RFC 7235），"bearer " 等写法必须同样接受。
        if (authorizationHeader == null || !authorizationHeader.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return null;
        }
        String token = authorizationHeader.substring(7).trim();
        return token.isEmpty() ? null : token;
    }
}
