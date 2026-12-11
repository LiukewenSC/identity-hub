package com.cu.identityhub.plugin.application.oauth2;

import com.cu.identityhub.plugin.application.oauth2.support.OAuth2EndpointException;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2UserInfoService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * OAuth2 userinfo 端点：兼容 /oidc/userinfo，并提供 /application/oauth2/userinfo。
 *
 * @author kewen
 * @since 2026-12-07
 */
@RestController
public class OAuth2UserInfoController {

    /** userinfo 共享服务。 */
    private final OAuth2UserInfoService userInfoService;

    public OAuth2UserInfoController(OAuth2UserInfoService userInfoService) {
        this.userInfoService = userInfoService;
    }

    /**
     * 使用 Bearer access token 返回用户声明。
     * 兼容 /oidc/userinfo 与插件新路径，失败统一返回 invalid_token。
     */
    @GetMapping({"/oidc/userinfo", "/application/oauth2/userinfo"})
    public ResponseEntity<?> userinfo(
            @RequestHeader(value = "Authorization", required = false) String authorizationHeader) {
        try {
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(userInfoService.userInfo(OAuth2ApplicationPlugin.PLUGIN_ID, authorizationHeader));
        } catch (OAuth2EndpointException e) {
            return error(e);
        }
    }

    /** 把契约异常转换为 userinfo 错误体，不回显 access token。 */
    private ResponseEntity<Map<String, String>> error(OAuth2EndpointException exception) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("error", exception.getError());
        body.put("error_description", exception.getMessage());
        return ResponseEntity.status(exception.getStatus())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body);
    }
}
