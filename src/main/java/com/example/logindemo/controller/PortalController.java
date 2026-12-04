package com.example.logindemo.controller;

import com.example.logindemo.controller.dto.LogoutResponse;
import com.example.logindemo.model.ApiResult;
import com.example.logindemo.service.LoginService;
import com.example.logindemo.service.impl.SessionCookieManager;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * 门户端点：下发 CSRF cookie 与登出；同时暴露 Open API 与 BFF 两套路径前缀。
 *
 * @author kewen
 * @since 2026-09-25
 */
@RestController
@RequestMapping({"/api/open/v2.0/public/portal", "/api/bff/v2.0/public/portal"})
public class PortalController {

    /** 会话 cookie 管理器。 */
    private final SessionCookieManager sessionCookieManager;

    /** 登录流程服务。 */
    private final LoginService loginService;

    public PortalController(SessionCookieManager sessionCookieManager, LoginService loginService) {
        this.sessionCookieManager = sessionCookieManager;
        this.loginService = loginService;
    }

    /** 生成 CSRF 令牌并写入 cookie，供后续非安全方法请求携带。 */
    @GetMapping("/user/index")
    public ApiResult<Void> portalIndex(HttpServletResponse response) {
        String csrfToken = UUID.randomUUID().toString();
        sessionCookieManager.writeCsrfCookie(response, csrfToken);
        return ApiResult.ok(null);
    }

    /** 登出：删除登录会话并清理 cookie，返回跳转地址。 */
    @GetMapping("/user/logout")
    public ApiResult<LogoutResponse> logout(HttpServletRequest request, HttpServletResponse response) {
        return ApiResult.ok(loginService.logout(request, response));
    }
}
