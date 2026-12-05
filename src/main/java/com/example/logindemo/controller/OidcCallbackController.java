package com.example.logindemo.controller;

import com.example.logindemo.config.AppProperties;
import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import com.example.logindemo.plugin.AuthResult;
import com.example.logindemo.plugin.RedirectCallbackRequest;
import com.example.logindemo.plugin.impl.OidcPlugin;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.util.Map;

/**
 * 外部 OIDC 回调控制器：校验浏览器 state 并跳转前端完成页。
 *
 * @author kewen
 * @since 2026-12-05
 */
@RestController
@RequestMapping("/api/bff/v2.0/public/authenticate")
public class OidcCallbackController {

    /** OIDC 协议插件。 */
    private final OidcPlugin oidcPlugin;

    /** 本地 OIDC 配置，用于构造前端回调地址。 */
    private final AppProperties.Oidc properties;

    public OidcCallbackController(OidcPlugin oidcPlugin, AppProperties appProperties) {
        this.oidcPlugin = oidcPlugin;
        this.properties = appProperties.getOidc();
    }

    /** 接收 IdP 回调，先比对 state Cookie，再委派插件完成协议验证。 */
    @GetMapping("/{enterpriseAuthId}/callback")
    public void callback(@PathVariable String enterpriseAuthId,
                         @RequestParam Map<String, String> parameters,
                         @CookieValue(value = "oidc_state", required = false) String stateCookie,
                         HttpServletResponse response) throws IOException {
        String state = parameters.get("state");
        if (state == null || !state.equals(stateCookie)) {
            redirect(response, redirectUrl(ErrorCode.OIDC_INVALID_STATE.getCode(), null, null));
            return;
        }
        try {
            AuthResult result = oidcPlugin.handleCallback(new RedirectCallbackRequest(
                    enterpriseAuthId, null, parameters));
            if (!result.isSuccess()) {
                redirect(response, redirectUrl(result.getErrorCode(), null, null));
                return;
            }
            redirect(response, redirectUrl(null, result.getLoginStateId(), result.getTraceId()));
        } catch (BusinessException e) {
            redirect(response, redirectUrl(e.getCode(), null, null));
        } catch (RuntimeException e) {
            redirect(response, redirectUrl(ErrorCode.AUTHENTICATION_FAILED.getCode(), null, null));
        }
    }

    /** 清除 state Cookie 后跳转前端，不在响应体中泄露协议材料。 */
    private void redirect(HttpServletResponse response, String url) throws IOException {
        Cookie stateCookie = new Cookie("oidc_state", "");
        stateCookie.setPath("/");
        stateCookie.setMaxAge(0);
        stateCookie.setAttribute("SameSite", "Lax");
        response.addCookie(stateCookie);
        response.sendRedirect(url);
    }

    /** 构造前端 Hash 路由回调地址，成功时携带流程 ID，失败时仅携带错误码。 */
    private String redirectUrl(String error, String loginStateId, String traceId) {
        UriComponentsBuilder fragment = UriComponentsBuilder.fromPath("/auth/callback");
        if (error != null) {
            fragment.queryParam("error", error);
        } else {
            fragment.queryParam("loginStateId", loginStateId)
                    .queryParam("traceId", traceId);
        }
        return UriComponentsBuilder.fromUriString(properties.getFrontendBaseUrl())
                .fragment(fragment.build().encode().toUriString())
                .build()
                .toUriString();
    }
}
