package com.cu.identityhub.plugin.application.oidc;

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
 * OIDC userinfo 端点：使用 Bearer access token 返回与 id_token 一致的 sub。
 *
 * @author kewen
 * @since 2026-12-07
 */
@RestController
public class OidcUserInfoController {

    /** OAuth2/OIDC 共享 userinfo 服务。 */
    private final OAuth2UserInfoService userInfoService;

    public OidcUserInfoController(OAuth2UserInfoService userInfoService) {
        this.userInfoService = userInfoService;
    }

    /**
     * 返回用户声明。
     * sub 必须与同一登录签发的 id_token 一致，供 SP 校验身份。
     */
    @GetMapping("/application/oidc/userinfo")
    public ResponseEntity<?> userinfo(
            @RequestHeader(value = "Authorization", required = false) String authorizationHeader) {
        try {
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(userInfoService.userInfo(OidcApplicationPlugin.PLUGIN_ID, authorizationHeader));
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
