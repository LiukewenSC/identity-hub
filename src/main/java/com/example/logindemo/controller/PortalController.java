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

@RestController
@RequestMapping({"/api/open/v2.0/public/portal", "/api/bff/v2.0/public/portal"})
public class PortalController {

    private final SessionCookieManager sessionCookieManager;
    private final LoginService loginService;

    public PortalController(SessionCookieManager sessionCookieManager, LoginService loginService) {
        this.sessionCookieManager = sessionCookieManager;
        this.loginService = loginService;
    }

    @GetMapping("/user/index")
    public ApiResult<Void> portalIndex(HttpServletResponse response) {
        String csrfToken = UUID.randomUUID().toString();
        sessionCookieManager.writeCsrfCookie(response, csrfToken);
        return ApiResult.ok(null);
    }

    @GetMapping("/user/logout")
    public ApiResult<LogoutResponse> logout(HttpServletRequest request, HttpServletResponse response) {
        return ApiResult.ok(loginService.logout(request, response));
    }
}
