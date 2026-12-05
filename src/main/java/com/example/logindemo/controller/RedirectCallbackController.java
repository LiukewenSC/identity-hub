package com.example.logindemo.controller;

import com.example.logindemo.config.AppProperties;
import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import com.example.logindemo.model.EnterpriseAuth;
import com.example.logindemo.plugin.AuthResult;
import com.example.logindemo.plugin.AuthenticationPlugin;
import com.example.logindemo.plugin.PluginRegistry;
import com.example.logindemo.plugin.RedirectAuthenticationPlugin;
import com.example.logindemo.plugin.RedirectCallbackRequest;
import com.example.logindemo.repository.EnterpriseAuthRepository;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * 跳转型认证协议回调控制器：按认证源实例分发给对应插件并跳转前端完成页。
 *
 * @author kewen
 * @since 2026-12-05
 */
@RestController
@RequestMapping("/api/bff/v2.0/public/authenticate")
public class RedirectCallbackController {

    /** 认证源实例仓储。 */
    private final EnterpriseAuthRepository enterpriseAuthRepository;

    /** 认证插件注册表。 */
    private final PluginRegistry pluginRegistry;

    /** 前端回调页地址。 */
    private final AppProperties appProperties;

    public RedirectCallbackController(EnterpriseAuthRepository enterpriseAuthRepository,
                                      PluginRegistry pluginRegistry,
                                      AppProperties appProperties) {
        this.enterpriseAuthRepository = enterpriseAuthRepository;
        this.pluginRegistry = pluginRegistry;
        this.appProperties = appProperties;
    }

    /** 接收 GET 协议回调，例如 OIDC 授权码响应。 */
    @GetMapping("/{enterpriseAuthId}/callback")
    public void callback(@PathVariable String enterpriseAuthId,
                         @RequestParam Map<String, String> parameters,
                         HttpServletRequest request,
                         HttpServletResponse response) throws IOException {
        handleCallback(enterpriseAuthId, parameters, request, response);
    }

    /** 接收 POST 协议回调，例如 SAML HTTP-POST binding。 */
    @PostMapping("/{enterpriseAuthId}/callback")
    public void callbackPost(@PathVariable String enterpriseAuthId,
                             @RequestParam Map<String, String> parameters,
                             HttpServletRequest request,
                             HttpServletResponse response) throws IOException {
        handleCallback(enterpriseAuthId, parameters, request, response);
    }

    private void handleCallback(String enterpriseAuthId, Map<String, String> parameters,
                                HttpServletRequest request, HttpServletResponse response) throws IOException {
        RedirectAuthenticationPlugin plugin = null;
        try {
            EnterpriseAuth auth = enterpriseAuthRepository.findByEnterpriseAuthId(enterpriseAuthId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_SOURCE_NOT_FOUND,
                            "Enterprise auth not found: " + enterpriseAuthId));
            if (!auth.isEnabled()) {
                throw new BusinessException(ErrorCode.AUTH_SOURCE_DISABLED);
            }
            AuthenticationPlugin authenticationPlugin = pluginRegistry
                    .findByAuthenticationPluginId(auth.getAuthenticationPluginId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.PLUGIN_NOT_FOUND,
                            "Plugin not found: " + auth.getAuthenticationPluginId()));
            if (!(authenticationPlugin instanceof RedirectAuthenticationPlugin redirectPlugin)) {
                throw new BusinessException(ErrorCode.PLUGIN_TYPE_MISMATCH);
            }
            plugin = redirectPlugin;
            AuthResult result = redirectPlugin.handleCallback(new RedirectCallbackRequest(
                    auth, null, parameters, readCookies(request)));
            if (!result.isSuccess()) {
                redirect(response, redirectUrl(result.getErrorCode(), null, null), plugin);
                return;
            }
            redirect(response, redirectUrl(null, result.getLoginStateId(), result.getTraceId()), plugin);
        } catch (BusinessException e) {
            redirect(response, redirectUrl(e.getCode(), null, null), plugin);
        } catch (RuntimeException e) {
            redirect(response, redirectUrl(ErrorCode.AUTHENTICATION_FAILED.getCode(), null, null), plugin);
        }
    }

    /** 清理插件声明的浏览器绑定 Cookie，不返回协议材料。 */
    private void redirect(HttpServletResponse response, String url, RedirectAuthenticationPlugin plugin)
            throws IOException {
        if (plugin != null && plugin.callbackCookieName() != null) {
            Cookie stateCookie = new Cookie(plugin.callbackCookieName(), "");
            stateCookie.setPath("/");
            stateCookie.setMaxAge(0);
            stateCookie.setAttribute("SameSite", "Lax");
            response.addCookie(stateCookie);
        }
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
        return UriComponentsBuilder.fromUriString(appProperties.getFrontendBaseUrl())
                .fragment(fragment.build().encode().toUriString())
                .build()
                .toUriString();
    }

    private Map<String, String> readCookies(HttpServletRequest request) {
        Map<String, String> cookies = new HashMap<>();
        Cookie[] values = request.getCookies();
        if (values != null) {
            for (Cookie cookie : values) {
                cookies.put(cookie.getName(), cookie.getValue());
            }
        }
        return cookies;
    }
}
