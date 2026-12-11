package com.cu.identityhub.plugin.application.oauth2;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 兼容旧静态 SP 的 /oauth/authorize：302 到通用应用授权入口并保留 query。
 *
 * @author kewen
 * @since 2026-12-07
 */
@RestController
public class OAuth2AuthorizationAliasController {

    /**
     * 旧路径转发到通用入口，并原样保留 query 参数。
     *
     * @throws IOException 写回 302 响应失败时抛出
     */
    @GetMapping("/oauth/authorize")
    public void authorize(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String query = request.getQueryString();
        String target = "/application/oauth2/authorize";
        if (query != null && !query.isBlank()) {
            target += "?" + query;
        }
        response.sendRedirect(target);
    }
}
