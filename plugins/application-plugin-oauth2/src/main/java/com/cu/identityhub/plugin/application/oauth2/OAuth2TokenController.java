package com.cu.identityhub.plugin.application.oauth2;

import com.cu.identityhub.plugin.application.oauth2.support.OAuth2EndpointException;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ProtocolSupport;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2RequestParameters;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2TokenEndpointService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * OAuth2 token 端点：兼容 /oauth/token，并提供 /application/oauth2/token。
 *
 * @author kewen
 * @since 2026-12-07
 */
@RestController
public class OAuth2TokenController {

    /** token 端点共享服务。 */
    private final OAuth2TokenEndpointService tokenEndpointService;

    /** 授权码/token TTL 与状态支持。 */
    private final OAuth2ProtocolSupport protocolSupport;

    public OAuth2TokenController(OAuth2TokenEndpointService tokenEndpointService,
                                 OAuth2ProtocolSupport protocolSupport) {
        this.tokenEndpointService = tokenEndpointService;
        this.protocolSupport = protocolSupport;
    }

    /**
     * 使用 authorization_code 兑换 access token。
     * 兼容 /oauth/token 与插件新路径，成功返回标准 OAuth2 token 字段。
     */
    @PostMapping({"/oauth/token", "/application/oauth2/token"})
    public ResponseEntity<?> token(HttpServletRequest request,
                                   @RequestHeader(value = "Authorization", required = false) String authorizationHeader) {
        try {
            OAuth2TokenEndpointService.TokenExchangeResult result = tokenEndpointService.exchange(
                    OAuth2ApplicationPlugin.PLUGIN_ID,
                    OAuth2RequestParameters.from(request),
                    authorizationHeader);

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("access_token", result.accessToken().getToken());
            body.put("token_type", "Bearer");
            body.put("expires_in", protocolSupport.getAccessTokenTtlSeconds());
            // 回带已授予 scope（非空才带），让 SP 知道本次实际授权范围。
            String grantedScope = result.accessToken().getScope();
            if (grantedScope != null && !grantedScope.isBlank()) {
                body.put("scope", grantedScope);
            }
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body);
        } catch (OAuth2EndpointException e) {
            return error(e);
        }
    }

    /** 把契约异常转换为 OAuth2 标准错误体，不回显协议材料。 */
    private ResponseEntity<Map<String, String>> error(OAuth2EndpointException exception) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("error", exception.getError());
        body.put("error_description", exception.getMessage());
        return ResponseEntity.status(exception.getStatus())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body);
    }
}
